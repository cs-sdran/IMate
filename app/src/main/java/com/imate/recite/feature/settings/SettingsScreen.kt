package com.imate.recite.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.ConfirmDialog

@Composable fun SettingsScreen(vm: MainViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle(); val keyPresent by vm.keyPresent.collectAsStateWithLifecycle(); val usage by vm.usage.collectAsStateWithLifecycle(); val backups by vm.backupFiles.collectAsStateWithLifecycle(); val preview by vm.restorePreview.collectAsStateWithLifecycle()
    var theme by remember(prefs) { mutableStateOf(prefs.theme) }; var font by remember(prefs) { mutableFloatStateOf(prefs.answerFontScale) }; var mode by remember(prefs) { mutableStateOf(prefs.studyMode) }
    var model by remember(prefs) { mutableStateOf(prefs.model) }; var budget by remember(prefs) { mutableStateOf(prefs.budget.toString()) }; var input by remember(prefs) { mutableStateOf(prefs.priceInput.toString()) }; var output by remember(prefs) { mutableStateOf(prefs.priceOutput.toString()) }
    var secret by remember { mutableStateOf("") }; var testing by remember { mutableStateOf(false) }; var exporting by remember { mutableStateOf(false) }; var clear by remember { mutableStateOf(false) }; var restoreConfirm by remember { mutableStateOf(false) }; var display by remember { mutableStateOf(true) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::preview) }
    LaunchedEffect(Unit) { vm.refreshBackups() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("外观与背诵", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ThemeMode.entries.forEach { value -> FilterChip(theme == value, { theme = value }, label = { Text(when(value) { ThemeMode.SYSTEM -> "跟随系统"; ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色" }) }) } }
        Text("答案字号 ${"%.1f".format(font)} 倍"); Slider(font, { font = it }, valueRange = 0.8f..1.6f, steps = 7)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(mode == StudyMode.RANDOM, { mode = StudyMode.RANDOM }, { Text("默认随机") }); FilterChip(mode == StudyMode.ORDERED, { mode = StudyMode.ORDERED }, { Text("默认顺序") }) }
        Button({ vm.savePreferences(prefs.copy(theme = theme, answerFontScale = font, studyMode = mode)) }, Modifier.fillMaxWidth()) { Text("保存外观设置") }
        HorizontalDivider(); Text("DeepSeek API", style = MaterialTheme.typography.titleLarge)
        Text(if (keyPresent) "API Key 已加密保存 · ••••••••" else "尚未配置 API Key")
        OutlinedTextField(secret, { secret = it }, label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ vm.saveSecret(secret); secret = "" }, enabled = secret.isNotBlank()) { Text("加密保存") }; OutlinedButton({ clear = true }, enabled = keyPresent) { Text("清除") }; TextButton({ testing = true }, enabled = keyPresent) { Text("测试") } }
        OutlinedTextField(model, { model = it }, label = { Text("模型 ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(budget, { budget = it }, label = { Text("单文档预算 USD") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(input, { input = it }, label = { Text("输入估价 USD / 百万 token") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(output, { output = it }, label = { Text("输出估价 USD / 百万 token") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button({ vm.savePreferences(prefs.copy(model = model, budget = budget.toDoubleOrNull() ?: -1.0, priceInput = input.toDoubleOrNull() ?: -1.0, priceOutput = output.toDoubleOrNull() ?: -1.0)) }, Modifier.fillMaxWidth()) { Text("保存 API 设置") }
        Text("请求 ${usage.size} 次 · 输入 ${usage.sumOf { it.inputTokens ?: 0 }} · 输出 ${usage.sumOf { it.outputTokens ?: 0 }}"); Text("估算费用 $${"%.4f".format(usage.sumOf { it.estimatedCost })} · 费用未知 ${usage.count { it.outcome == "UNKNOWN" || it.outcome == "PENDING" }} 次")
        OutlinedButton(vm::clearCache, Modifier.fillMaxWidth()) { Text("清理独立解析缓存") }
        HorizontalDivider(); Text("备份与恢复", style = MaterialTheme.typography.titleLarge)
        Text("备份包含正式题库、来源和外观设置。未确认草稿、会话和 Key 不随备份导出。")
        Button(vm::createBackup, Modifier.fillMaxWidth()) { Text("创建本地备份") }
        OutlinedButton({ exporting = true }, Modifier.fillMaxWidth()) { Text("导出 JSON 到文件") }; OutlinedButton({ open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.fillMaxWidth()) { Text("选择 JSON 恢复") }
        Text("本地历史 · ${backups.size} 份", style = MaterialTheme.typography.titleMedium)
        backups.forEach { file -> OutlinedButton({ vm.previewLocal(file) }, Modifier.fillMaxWidth()) { Text("${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(file.lastModified())} · ${file.length() / 1024} KB") } }
    }
    if (testing) ConfirmDialog("测试 API", "将发送一段虚构示例并产生少量 API 费用。", { testing = false }, { testing = false; vm.testSecret() })
    if (clear) ConfirmDialog("清除 API Key", "清除后需要重新填写 Key 才能解析文档。", { clear = false }, { clear = false; vm.clearSecret() })
    if (exporting) ConfirmDialog("导出备份", "导出的 JSON 未加密，请妥善保存。", { exporting = false }, { exporting = false; create.launch("imate-backup-${System.currentTimeMillis()}.json") })
    preview?.let { value -> AlertDialog(onDismissRequest = vm::discardPreview, title = { Text("恢复预览 · v${value.formatVersion}") }, text = { Column { Text("通用：${value.generalCategories} 类 / ${value.generalQuestions} 道题\n项目：${value.projects} 个仓库 / ${value.projectQuestions} 道题\n${value.counts.sources} 条来源\n导出时间 ${value.exportedAt}"); Text("将全量覆盖通用及项目题库，清除会话和未确认任务；恢复前自动备份当前题库。"); if (value.formatVersion == 1) Text("此 v1 备份仅包含通用题库，当前项目仓库会被覆盖清除。", color = MaterialTheme.colorScheme.error); Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(display, { display = it }); Text("恢复外观设置") } } }, confirmButton = { TextButton({ restoreConfirm = true }) { Text("继续") } }, dismissButton = { TextButton(vm::discardPreview) { Text("取消") } }) }
    if (restoreConfirm) ConfirmDialog("再次确认覆盖", "确认以预览备份替换当前正式题库？", { restoreConfirm = false }, { restoreConfirm = false; vm.restore(display) }, "覆盖恢复")
}
