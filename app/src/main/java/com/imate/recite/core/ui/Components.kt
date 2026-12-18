package com.imate.recite.core.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.QuestionStatus

fun statusLabel(status: String): String = when(status) { QuestionStatus.LEARNING.name -> "正在背"; QuestionStatus.MASTERED.name -> "已背熟"; else -> "未开始" }

@Composable fun CategoryPicker(categories: List<Category>, selected: String?, onSelect: (String?) -> Unit, all: Boolean = false, label: String = "分类") {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$label · ${categories.find { it.id == selected }?.name ?: if (all) "全部分类" else "请选择"}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (all) DropdownMenuItem(text = { Text("全部分类") }, onClick = { onSelect(null); open = false })
            categories.forEach { category -> DropdownMenuItem(text = { Text(category.name) }, onClick = { onSelect(category.id); open = false }) }
        }
    }
}

@Composable fun ConfirmDialog(title: String, text: String, dismiss: () -> Unit, confirm: () -> Unit, action: String = "确定") = AlertDialog(
    onDismissRequest = dismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onClick = confirm) { Text(action) } }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })

@Composable fun AnswerRenderer(answer: String?, scale: Float = 1f) {
    if (answer.isNullOrBlank()) { Text("暂无答案，可在题库中补充。", color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val sections = answer.split(Regex("(?m)^```[^\\n]*\\n?"))
    sections.forEachIndexed { index, section ->
        if (section.isNotEmpty()) {
            if (index % 2 == 1) Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Text(section.trimEnd('\n'), modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), fontFamily = FontFamily.Monospace, fontSize = (14 * scale).sp)
            } else Text(section, fontSize = (16 * scale).sp, lineHeight = (24 * scale).sp)
        }
    }
}
