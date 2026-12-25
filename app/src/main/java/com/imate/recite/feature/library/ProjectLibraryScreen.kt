package com.imate.recite.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.normalizeName
import com.imate.recite.core.ui.*

@Composable fun ProjectLibraryScreen(vm: MainViewModel, open: (String) -> Unit) {
    val projects by vm.projects.collectAsStateWithLifecycle()
    val stats by vm.projectStats.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    var deleteStep by remember { mutableIntStateOf(0) }
    val counts = remember(stats) { stats.associateBy { it.id } }
    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { ActionButton("新建项目仓库", { creating = true }, Modifier.fillMaxWidth(), Icons.Outlined.Add) }
        if (projects.isEmpty()) item {
            EmptyState(Icons.Outlined.FolderOpen, "还没有项目仓库", "为每个项目单独整理问答。创建仓库后可导入资料或手动录题。")
        } else item { SectionTitle("项目仓库", Modifier.padding(top = 22.dp, bottom = 8.dp)) }
        items(projects, key = { it.id }) { project ->
            val count = counts[project.id]
            val total = count?.total ?: 0
            val mastered = count?.mastered ?: 0
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "打开仓库") { open(project.id) }
                    .padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Outlined.FolderOpen)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(project.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("$total 道题 · 已背熟 $mastered 道", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        if (count != null && total > 0) {
                            MasteryProgress(mastered, total, Modifier.widthIn(max = 200.dp))
                            Text("${count.notStarted} 未开始 · ${count.learning} 正在背", style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant)
                        }
                    }
                }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "${project.name}的更多操作", tint = colors.onSurfaceVariant) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("重命名") }, leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                            onClick = { menu = false; renaming = project })
                        DropdownMenuItem(text = { Text("删除仓库", color = colors.error) }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = colors.error) },
                            onClick = { menu = false; deleting = project; deleteStep = 1 })
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
    if (creating) ProjectNameDialog(vm, null, { creating = false }) { creating = false; open(it) }
    renaming?.let { project -> ProjectNameDialog(vm, project, { renaming = null }) { renaming = null } }
    deleting?.let { project ->
        val count = stats.find { it.id == project.id }?.total ?: 0
        val hasActive = jobs.any { it.targetBankId == project.id && it.state !in setOf("CONFIRMED", "CANCELLED") }
        if (hasActive) AlertDialog(onDismissRequest = { deleting = null }, title = { Text("项目存在未完成导入") },
            text = { Text("请先完成或取消该项目的导入任务，再删除仓库。") }, confirmButton = { TextButton({ deleting = null }) { Text("知道了") } })
        else if (deleteStep == 1) ConfirmDialog("删除 ${project.name}？", "仓库内 $count 道题目（含已背熟题）与学习记录将被删除。", { deleting = null }, {
            deleteStep = 2
        }, "继续")
        else ConfirmDialog("再次确认删除", "将永久删除 ${project.name} 的 $count 道题。", { deleting = null }, { vm.deleteProject(project.id) { deleting = null } }, "确认删除")
    }
}

@Composable fun ProjectNameDialog(vm: MainViewModel, editing: Category?, dismiss: () -> Unit, selected: (String) -> Unit) {
    val projects by vm.projects.collectAsStateWithLifecycle()
    var name by remember(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
    val duplicate = projects.firstOrNull { it.id != editing?.id && it.normalizedName == normalizeName(name) }
    val valid = name.trim().isNotBlank() && name.trim().length <= 50 && name.none { it.isISOControl() }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (editing == null) "新建项目仓库" else "重命名项目仓库") }, text = {
        Column {
            OutlinedTextField(name, { name = it }, label = { Text("仓库名称") }, modifier = Modifier.fillMaxWidth(), singleLine = true, isError = duplicate != null || name.trim().length > 50)
            duplicate?.let { Text("已有同名仓库 ${it.name}", color = MaterialTheme.colorScheme.error) }
            Text("1–50 个字符", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        if (duplicate != null && editing == null) TextButton({ selected(duplicate.id) }) { Text("选择已有仓库") }
        else TextButton({ vm.saveProject(name, editing?.id, selected) }, enabled = valid && duplicate == null) { Text(if (editing == null) "创建仓库" else "保存") }
    }, dismissButton = { TextButton(dismiss) { Text("取消") } })
}

@Composable fun ProjectPickerDialog(vm: MainViewModel, dismiss: () -> Unit, selected: (String) -> Unit) {
    val projects by vm.projects.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    if (creating) ProjectNameDialog(vm, null, { creating = false }, selected)
    else AlertDialog(onDismissRequest = dismiss, title = { Text("选择项目仓库") }, text = {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            projects.forEach { project -> OutlinedButton({ selected(project.id) }, Modifier.fillMaxWidth()) { Text(project.name) } }
            Button({ creating = true }, Modifier.fillMaxWidth()) { Text("新建项目仓库") }
        }
    }, confirmButton = {}, dismissButton = { TextButton(dismiss) { Text("取消") } })
}
