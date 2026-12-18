package com.imate.recite.feature.study

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.AnswerRenderer

@Composable fun StudyScreen(vm: MainViewModel, onBack: () -> Unit, onRestart: () -> Unit) {
    val round by vm.round.collectAsStateWithLifecycle(); val question by vm.current.collectAsStateWithLifecycle(); val prefs by vm.preferences.collectAsStateWithLifecycle(); val busy by vm.busy.collectAsStateWithLifecycle()
    val session = round ?: return
    val projects by vm.projects.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val currentId = session.currentId
    var visible by remember(session.id, currentId) { mutableStateOf(false) }; var expanded by remember(currentId) { mutableStateOf(false) }
    val item = question?.takeIf { it.id == currentId }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(when (session.scopeType) {
            StudyScopeType.PROJECT_BANK -> projects.find { it.id == session.categoryId }?.name ?: "项目已删除"
            StudyScopeType.GENERAL_CATEGORY -> categories.find { it.id == session.categoryId }?.name ?: "通用分类"
            StudyScopeType.GENERAL_ALL -> "全部通用题"
        }, style = MaterialTheme.typography.titleMedium)
        if (session.state != RoundState.ACTIVE) {
            Spacer(Modifier.weight(1f)); Text(if (session.state == RoundState.EMPTY) "没有可背诵题目" else "本轮背诵完成", style = MaterialTheme.typography.headlineMedium)
            Text("已看 ${session.visitedIds.size} 道 · 本轮已背熟 ${session.masteredIds.size} 道 · 剩余 ${session.activeIds.size} 道")
            session.undo?.let { undo -> OutlinedButton({ vm.studyAction(session.id, StudyAction.Undo(undo.questionId, undo.masteredAt)) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("撤销最近一次背熟") } }
            Button(onRestart, Modifier.fillMaxWidth()) { Text("开始新一轮") }; TextButton(onBack, Modifier.fillMaxWidth()) { Text("返回题库") }; Spacer(Modifier.weight(1f))
        } else if (item == null) CircularProgressIndicator()
        else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${session.cursor + 1} / ${session.activeIds.size}", style = MaterialTheme.typography.titleLarge)
                Text("本轮已熟 ${session.masteredIds.size} / ${session.originalIds.size}")
            }
            LinearProgressIndicator(progress = { (session.cursor + 1).toFloat() / session.activeIds.size }, modifier = Modifier.fillMaxWidth())
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall, maxLines = if (expanded) Int.MAX_VALUE else 4, modifier = if (expanded) Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState()) else Modifier)
                    if (item.title.length > 70) TextButton({ expanded = !expanded }) { Text(if (expanded) "收起题目" else "展开题目") }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Button({ visible = !visible }, Modifier.weight(1f)) { Text(if (visible) "隐藏答案" else "查看答案") }
                if (visible && item.answer != null) TextButton({ clipboard.setText(AnnotatedString(item.answer)) }) { Text("复制答案") }
            }
            Card(Modifier.fillMaxWidth().weight(1f)) {
                if (visible) key(currentId) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) { AnswerRenderer(item.answer, prefs.answerFontScale) } }
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("先回忆，再查看答案") }
            }
            Button({ vm.studyAction(session.id, StudyAction.Master(item.id, now())) }, Modifier.fillMaxWidth(), enabled = !busy && item.status == QuestionStatus.LEARNING.name) { Text("已背熟") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton({ vm.studyAction(session.id, StudyAction.Previous(item.id)) }, Modifier.weight(1f), enabled = !busy && session.cursor > 0) { Text("上一题") }
                OutlinedButton({ vm.studyAction(session.id, StudyAction.Next(item.id)) }, Modifier.weight(1f), enabled = !busy) { Text("跳过") }
                OutlinedButton({ vm.studyAction(session.id, StudyAction.Next(item.id)) }, Modifier.weight(1f), enabled = !busy) { Text("下一题") }
            }
            session.undo?.let { undo -> TextButton({ vm.studyAction(session.id, StudyAction.Undo(undo.questionId, undo.masteredAt)) }, enabled = !busy) { Text("撤销最近一次背熟") } }
        }
    }
}
