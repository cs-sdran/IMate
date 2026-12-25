package com.imate.recite.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.ConnectionTest
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.*
import java.text.DateFormat

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val keyPresent by vm.keyPresent.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val backups by vm.backupFiles.collectAsStateWithLifecycle()
    val preview by vm.restorePreview.collectAsStateWithLifecycle()
    val test by vm.apiConnectionTest.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var theme by remember(prefs.theme) { mutableStateOf(prefs.theme) }
    var font by remember(prefs.answerFontScale) { mutableFloatStateOf(prefs.answerFontScale) }
    var mode by remember(prefs.studyMode) { mutableStateOf(prefs.studyMode) }
    var model by remember(prefs.model) { mutableStateOf(prefs.model) }
    var budget by remember(prefs.budget) { mutableStateOf(prefs.budget.toString()) }
    var input by remember(prefs.priceInput) { mutableStateOf(prefs.priceInput.toString()) }
    var output by remember(prefs.priceOutput) { mutableStateOf(prefs.priceOutput.toString()) }
    var secret by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var restoreConfirm by remember { mutableStateOf(false) }
    var restoreAppearance by remember { mutableStateOf(true) }
    var advanced by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::preview) }
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { vm.refreshBackups() }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsGroup("外观", Icons.Outlined.Palette) {
            Text("应用主题", style = MaterialTheme.typography.titleSmall)
            SegmentedOptions(ThemeMode.entries, theme, { value ->
                when (value) {
                    ThemeMode.SYSTEM -> "跟随系统"
                    ThemeMode.LIGHT -> "浅色"
                    ThemeMode.DARK -> "深色"
                }
            }, { theme = it })
            Text("答案字号 · ${"%.1f".format(font)}×", style = MaterialTheme.typography.titleSmall)
            Slider(font, { font = it }, valueRange = 0.8f..1.6f, steps = 7)
            Text("预览答案字号", fontSize = MaterialTheme.typography.bodyLarge.fontSize * font, color = colors.onSurfaceVariant)
            ActionButton("保存外观", { vm.savePreferences(prefs.copy(theme = theme, answerFontScale = font)) },
                Modifier.fillMaxWidth(), enabled = !busy && (theme != prefs.theme || font != prefs.answerFontScale))
        }

        SettingsGroup("背诵", Icons.AutoMirrored.Outlined.MenuBook) {
            Text("默认题目顺序", style = MaterialTheme.typography.titleSmall)
            SegmentedOptions(StudyMode.entries, mode, { if (it == StudyMode.RANDOM) "随机" else "顺序" }, { mode = it })
            ActionButton("保存背诵设置", { vm.savePreferences(prefs.copy(studyMode = mode)) },
                Modifier.fillMaxWidth(), enabled = !busy && mode != prefs.studyMode)
        }

        SettingsGroup("DeepSeek API", Icons.Outlined.Key) {
            Tag(if (keyPresent) "API Key 已加密保存" else "尚未配置 API Key",
                if (keyPresent) successColor() else colors.onSurfaceVariant,
                if (keyPresent) successFill() else colors.surfaceVariant)
            OutlinedTextField(
                secret, { secret = it }, modifier = Modifier.fillMaxWidth(), label = { Text("API Key") },
                placeholder = { Text(if (keyPresent) "输入新 Key 以替换" else "输入你的 API Key") },
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton({ showSecret = !showSecret }, enabled = secret.isNotEmpty()) {
                        Icon(if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (showSecret) "隐藏输入的 Key" else "显示输入的 Key")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("加密保存", {
                    vm.saveSecret(secret)
                    secret = ""
                    showSecret = false
                }, Modifier.weight(1f), enabled = !busy && secret.isNotBlank())
                OutlinedButton({ testing = true }, Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small, enabled = !busy && keyPresent,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) { Text("测试连接") }
            }
            if (keyPresent) TextButton({ clear = true }, enabled = !busy) { Text("清除 API Key", color = if (busy) colors.onSurfaceVariant else colors.error) }
            when (val result = test) {
                ConnectionTest.Idle -> Unit
                ConnectionTest.Running -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
                    Text("正在测试已保存的模型配置…", style = MaterialTheme.typography.bodyMedium)
                }
                ConnectionTest.Passed -> Tag("连接成功 · JSON 解析通过", successColor(), successFill())
                is ConnectionTest.Failed -> {
                    Tag("连接失败", colors.onErrorContainer, colors.errorContainer)
                    Text(result.description, style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            TextButton({ advanced = !advanced }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
                Text("模型、预算与用量", Modifier.weight(1f))
                Icon(if (advanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
            if (advanced) {
                OutlinedTextField(model, { model = it }, label = { Text("模型 ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                DecimalSetting("单文档预算 USD", budget) { budget = it }
                DecimalSetting("输入估价 USD / 百万 token", input) { input = it }
                DecimalSetting("输出估价 USD / 百万 token", output) { output = it }
                val budgetValue = budget.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
                val inputValue = input.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                val outputValue = output.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                ActionButton("保存 API 设置", {
                    if (budgetValue != null && inputValue != null && outputValue != null) {
                        vm.savePreferences(prefs.copy(model = model, budget = budgetValue, priceInput = inputValue, priceOutput = outputValue))
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy && model.isNotBlank() && budgetValue != null && inputValue != null && outputValue != null)
                HorizontalDivider(color = colors.outlineVariant)
                Text("请求 ${usage.size} 次 · 输入 ${usage.sumOf { it.inputTokens ?: 0 }} · 输出 ${usage.sumOf { it.outputTokens ?: 0 }}",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text("估算费用 $${"%.4f".format(usage.sumOf { it.estimatedCost })} · 费用未知 ${usage.count { it.outcome in setOf("UNKNOWN", "PENDING") }} 次",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                TextButton(vm::clearCache, enabled = !busy) { Text("清理独立解析缓存") }
            }
        }

        SettingsGroup("备份与恢复", Icons.Outlined.Backup) {
            Text("备份包含正式题库、来源和外观设置。未确认草稿、会话和 Key 不随备份导出。",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            ActionButton("创建本地备份", vm::createBackup, Modifier.fillMaxWidth(), enabled = !busy)
            TextButton({ exporting = true }, Modifier.fillMaxWidth(), enabled = !busy) { Text("导出 JSON 到文件") }
            TextButton({ open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                Modifier.fillMaxWidth(), enabled = !busy) { Text("选择 JSON 恢复") }
            HorizontalDivider(color = colors.outlineVariant)
            Text("本地历史 · ${backups.size} 份", style = MaterialTheme.typography.titleSmall)
            val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
            backups.forEach { file ->
                TextButton({ vm.previewLocal(file) }, Modifier.fillMaxWidth(), enabled = !busy) {
                    Text("${dateFormat.format(java.util.Date(file.lastModified()))} · ${file.length() / 1024} KB", Modifier.weight(1f))
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp))
                }
            }
        }
    }

    if (testing) ConfirmDialog("测试 API 连接", "将用已保存的 Key 和模型发送一段虚构示例，并产生少量 API 费用。",
        { testing = false }, { testing = false; vm.testSecret() }, "开始测试")
    if (clear) ConfirmDialog("清除 API Key", "清除后需要重新填写 Key 才能解析文档。",
        { clear = false }, { clear = false; vm.clearSecret() }, "清除")
    if (exporting) ConfirmDialog("导出备份", "导出的 JSON 未加密，请妥善保存。",
        { exporting = false }, { exporting = false; create.launch("imate-backup-${System.currentTimeMillis()}.json") }, "选择保存位置")
    preview?.let { value ->
        AlertDialog(onDismissRequest = vm::discardPreview, title = { Text("恢复预览 · v${value.formatVersion}") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("通用：${value.generalCategories} 类 / ${value.generalQuestions} 道题\n项目：${value.projects} 个仓库 / ${value.projectQuestions} 道题\n${value.counts.sources} 条来源\n导出时间 ${value.exportedAt}")
                Text("将全量覆盖通用及项目题库，清除会话和未确认任务。恢复前自动备份当前题库。")
                if (value.formatVersion == 1) Text("此 v1 备份仅包含通用题库，当前项目仓库会被覆盖清除。", color = colors.error)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(restoreAppearance, { restoreAppearance = it }); Text("恢复外观设置") }
            }
        }, confirmButton = { TextButton({ restoreConfirm = true }) { Text("继续") } },
            dismissButton = { TextButton(vm::discardPreview) { Text("取消") } })
    }
    if (restoreConfirm) ConfirmDialog("再次确认覆盖", "确认以预览备份替换当前正式题库？",
        { restoreConfirm = false }, { restoreConfirm = false; vm.restore(restoreAppearance) }, "覆盖恢复")
}

@Composable
private fun SettingsGroup(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Panel(content = content)
    }
}

@Composable
private fun DecimalSetting(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}
