package com.imate.recite.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.normalizeName
import com.imate.recite.core.ui.ConfirmDialog

@Composable fun ProjectLibraryScreen(vm: MainViewModel, open: (String) -> Unit) {
    val projects by vm.projects.collectAsStateWithLifecycle()
    val stats by vm.projectStats.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    var deleteStep by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Button({ creating = true }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Text("新建项目仓库") } }
        if (projects.isEmpty()) item { Text("还没有项目仓库。创建后可以导入资料或手动录题。", style = MaterialTheme.typography.bodyMedium) }
        items(projects, key = { it.id }) { project ->
            val count = stats.find { it.id == project.id }
            Card(onClick = { open(project.id) }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(project.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Text("${count?.total ?: 0} 道"); Icon(Icons.Outlined.ChevronRight, null)
                    }
                    Text("${count?.notStarted ?: 0} 未开始 · ${count?.learning ?: 0} 正在背 · ${count?.mastered ?: 0} 已熟")
                    LinearProgressIndicator(progress = { if ((count?.total ?: 0) == 0) 0f else count!!.mastered.toFloat() / count.total }, modifier = Modifier.fillMaxWidth())
                    Row {
                        TextButton({ renaming = project }) { Text("重命名") }
                        TextButton({ deleting = project; deleteStep = 1 }) { Text("删除仓库") }
                    }
                }
            }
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
            if (count > 0) deleteStep = 2 else vm.deleteProject(project.id) { deleting = null }
        }, if (count > 0) "继续" else "删除")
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
            OutlinedTextField(name, { name = it }, label = { Text("仓库名称") }, placeholder = { Text("例如 ServicePilot") }, singleLine = true, isError = duplicate != null || name.trim().length > 50)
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
