package com.imate.recite.core.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.QuestionStatus

fun statusLabel(status: String): String = when (status) {
    QuestionStatus.LEARNING.name -> "正在背"
    QuestionStatus.MASTERED.name -> "已背熟"
    else -> "未开始"
}

@Composable
fun CategoryPicker(categories: List<Category>, selected: String?, onSelect: (String?) -> Unit, all: Boolean = false, label: String = "分类") {
    var open by remember { mutableStateOf(false) }
    val value = categories.find { it.id == selected }?.name ?: if (all) "全部分类" else "请选择"
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Text("$label · $value", Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (all) DropdownMenuItem(text = { Text("全部分类") }, onClick = { onSelect(null); open = false })
            categories.forEach { category ->
                DropdownMenuItem(text = { Text(category.name) }, onClick = { onSelect(category.id); open = false })
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, dismiss: () -> Unit, confirm: () -> Unit, action: String = "确定") {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) },
        text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = confirm) { Text(action) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

internal data class AnswerBlock(val text: String, val codeLanguage: String? = null)

private val codeFence = Regex("""^ {0,3}(`{3,}|~{3,})(.*)$""")
private val markdownHeading = Regex("""^ {0,3}(#{1,6})\s+(.+)$""")
private val markdownMarker = Regex("""^(\s*)([-+*])\s+""")
private val inlineMarkup = Regex("""(`+[^`\n]+`+)|(\*\*[^*\n]+\*\*)|(__[^_\n]+__)|(?<!\*)\*[^*\n]+\*(?!\*)""")

internal fun answerBlocks(answer: String): List<AnswerBlock> {
    val blocks = mutableListOf<AnswerBlock>()
    val lines = mutableListOf<String>()
    var fence: String? = null
    var language: String? = null
    fun flush() {
        if (lines.any { it.isNotBlank() }) blocks.add(AnswerBlock(lines.joinToString("\n"), language))
        lines.clear()
    }
    answer.lineSequence().forEach { line ->
        val marker = codeFence.matchEntire(line)
        val current = fence
        if (marker != null && current == null) {
            flush()
            fence = marker.groupValues[1]
            language = marker.groupValues[2].trim().substringBefore(' ')
        } else if (marker != null && current != null && marker.groupValues[1].first() == current.first() &&
            marker.groupValues[1].length >= current.length && marker.groupValues[2].isBlank()) {
            flush()
            fence = null
            language = null
        } else if (current == null && line.isBlank()) {
            flush()
        } else if (current == null && markdownHeading.matches(line)) {
            flush()
            blocks.add(AnswerBlock(line))
        } else {
            lines.add(line)
        }
    }
    flush()
    return blocks
}

@Composable
fun AnswerRenderer(answer: String?, scale: Float = 1f) {
    if (answer.isNullOrBlank()) {
        Text("暂无答案，可在题库中补充。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val blocks = remember(answer) { answerBlocks(answer) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        blocks.forEach { block ->
            val language = block.codeLanguage
            if (language != null) {
                Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, colors.outlineVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (language.isNotEmpty()) Text(language, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(block.text, Modifier.horizontalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace,
                            fontSize = (14 * scale).sp, lineHeight = (21 * scale).sp, softWrap = false)
                    }
                }
            } else {
                val heading = markdownHeading.matchEntire(block.text)
                val content = heading?.groupValues?.get(2) ?: block.text.lineSequence().joinToString("\n") { line ->
                    markdownMarker.replaceFirst(line, "$1• ")
                }
                val formatted = buildAnnotatedString {
                    var offset = 0
                    inlineMarkup.findAll(content).forEach { token ->
                        append(content.substring(offset, token.range.first))
                        val value = token.value
                        when {
                            value.startsWith('`') -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace,
                                color = colors.onPrimaryContainer, background = colors.primaryContainer)) { append(value.trim('`')) }
                            value.startsWith("**") || value.startsWith("__") ->
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(value.drop(2).dropLast(2)) }
                            else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(value.drop(1).dropLast(1)) }
                        }
                        offset = token.range.last + 1
                    }
                    append(content.substring(offset))
                }
                Text(formatted, fontSize = ((if (heading != null) 18 else 16) * scale).sp,
                    lineHeight = ((if (heading != null) 27 else 26) * scale).sp,
                    fontWeight = if (heading != null) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
