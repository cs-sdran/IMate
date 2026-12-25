package com.imate.recite.feature.study

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.Question
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.*

@Composable
fun StudyScreen(vm: MainViewModel, onBack: () -> Unit, onRestart: () -> Unit) {
    val round by vm.round.collectAsStateWithLifecycle()
    val question by vm.current.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val session = round
    if (session == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val scopeName = when (session.scopeType) {
        StudyScopeType.PROJECT_BANK -> projects.find { it.id == session.categoryId }?.name ?: "项目题库"
        StudyScopeType.GENERAL_CATEGORY -> categories.find { it.id == session.categoryId }?.name ?: "通用分类"
        StudyScopeType.GENERAL_ALL -> "全部通用题"
    }
    val colors = MaterialTheme.colorScheme
    val item = question?.takeIf { it.id == session.currentId }
    var answerVisible by remember(session.id, session.currentId) { mutableStateOf(false) }
    fun act(action: StudyAction) = vm.studyAction(session.id, action)
    if (session.state != RoundState.ACTIVE) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EmptyState(
                if (session.state == RoundState.EMPTY) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Check,
                if (session.state == RoundState.EMPTY) "没有可背诵的题目" else "本轮背诵完成",
                "$scopeName\n已看 ${session.visitedIds.size} 道 · 已背熟 ${session.masteredIds.size} 道 · 剩余 ${session.activeIds.size} 道"
            )
            session.undo?.let { undo ->
                OutlinedButton({ act(StudyAction.Undo(undo.questionId, undo.masteredAt)) }, Modifier.fillMaxWidth(), enabled = !busy) {
                    Text("撤销最近一次背熟")
                }
            }
            ActionButton("开始新一轮", onRestart, Modifier.fillMaxWidth())
            TextButton(onBack, Modifier.fillMaxWidth()) { Text("返回题库") }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(scopeName, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("第 ${session.cursor + 1} / ${session.activeIds.size} 题", style = MaterialTheme.typography.labelLarge)
            }
            LinearProgressIndicator(
                progress = { (session.cursor + 1).toFloat() / session.activeIds.size.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth().height(4.dp), trackColor = colors.surfaceContainerHighest,
                gapSize = 0.dp, drawStopIndicator = {}
            )
        }
        AnimatedContent(targetState = question, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentKey = { it?.id }, transitionSpec = {
                (fadeIn(tween(180)) + slideInHorizontally(tween(200)) { it / 14 }) togetherWith fadeOut(tween(100))
            }, label = "切换题目") { displayed ->
            if (displayed == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else key(session.id, displayed.id) {
                StudyContent(displayed, prefs.answerFontScale, answerVisible && displayed.id == session.currentId) { answerVisible = it }
            }
        }
        Surface(color = colors.surface) {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = colors.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton({ item?.let { act(StudyAction.Next(it.id)) } },
                            Modifier.weight(1f).heightIn(min = 48.dp), enabled = item != null && !busy,
                            shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                            Text("未掌握 · 跳过")
                        }
                        ActionButton("已背熟", { item?.let { act(StudyAction.Master(it.id, now())) } }, Modifier.weight(1f),
                            Icons.Outlined.Check, enabled = !busy && item?.status == QuestionStatus.LEARNING.name)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ item?.let { act(StudyAction.Previous(it.id)) } }, enabled = item != null && !busy && session.cursor > 0,
                            contentPadding = PaddingValues(horizontal = 4.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("上一题") }
                        Text("${session.masteredIds.size} 道已背熟", style = MaterialTheme.typography.bodySmall, color = successColor(),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        TextButton({ item?.let { act(StudyAction.Next(it.id)) } }, enabled = item != null && !busy,
                            contentPadding = PaddingValues(horizontal = 4.dp)) { Text("下一题"); Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp)) }
                    }
                    session.undo?.let { undo ->
                        TextButton({ act(StudyAction.Undo(undo.questionId, undo.masteredAt)) }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text("撤销最近一次背熟")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyContent(item: Question, answerScale: Float, visible: Boolean, onVisibilityChange: (Boolean) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SelectionContainer {
            Text(item.title, style = MaterialTheme.typography.headlineSmall)
        }
        if (!visible) {
            OutlinedButton({ onVisibilityChange(true) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) {
                Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("查看答案")
            }
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("参考答案", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                item.answer?.takeIf { it.isNotBlank() }?.let { answer ->
                    IconButton({ clipboard.setText(AnnotatedString(answer)) }) { Icon(Icons.Outlined.ContentCopy, "复制答案") }
                }
                IconButton({ onVisibilityChange(false) }) { Icon(Icons.Outlined.VisibilityOff, "隐藏答案") }
            }
            SelectionContainer { AnswerRenderer(item.answer, answerScale) }
        }
    }
}
