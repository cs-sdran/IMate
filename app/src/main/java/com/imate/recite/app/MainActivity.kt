package com.imate.recite.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.imate.recite.core.domain.ThemeMode
import com.imate.recite.feature.library.*
import com.imate.recite.feature.study.StudyScreen
import com.imate.recite.feature.importer.ImportScreen
import com.imate.recite.feature.settings.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { val vm: MainViewModel = viewModel(); IMateApp(vm) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun IMateApp(vm: MainViewModel) {
    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val dark = when (preferences.theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val colors = if (dark) darkColorScheme(primary = Color(0xffa9d4b5), secondary = Color(0xffd2c6ae), surface = Color(0xff1b231f))
        else lightColorScheme(primary = Color(0xff346b4b), secondary = Color(0xff6a7152), surface = Color(0xfff9faf5), background = Color(0xfff4f6f0), primaryContainer = Color(0xffd6ead8))
    MaterialTheme(colorScheme = colors) {
        var route by rememberSaveable { mutableStateOf("library") }
        val snackbar = remember { SnackbarHostState() }
        val message by vm.message.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        val top = route in listOf("library", "import", "settings")
        fun back() { route = when(route) { "question" -> "questions"; "study" -> "start"; else -> "library" } }
        BackHandler(!top) { back() }
        LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); if (vm.message.value == it) vm.message.value = null } }
        Scaffold(
            topBar = { TopAppBar(title = { Text(when(route) { "library" -> "IMate"; "questions" -> "题目列表"; "question" -> "题目编辑"; "categories" -> "分类管理"; "start" -> "开始背诵"; "study" -> "背诵"; "import" -> "导入资料"; else -> "设置" }, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { if (!top) IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } },
                actions = { if (route == "library") IconButton({ route = "categories" }) { Icon(Icons.Outlined.Edit, "管理分类") } }) },
            bottomBar = { if (top) NavigationBar {
                listOf(Triple("library", "题库", Icons.Outlined.Book), Triple("import", "导入", Icons.Outlined.UploadFile), Triple("settings", "设置", Icons.Outlined.Settings)).forEach { (id, name, icon) ->
                    NavigationBarItem(selected = route == id, onClick = { route = id }, icon = { Icon(icon, name) }, label = { Text(name) })
                }
            } }, snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                when (route) {
                    "library" -> LibraryScreen(vm, onQuestions = { category, status -> vm.filter.value = QuestionFilter(category, status); route = "questions" }, onStudy = { route = "start" }, onAdd = { vm.selectQuestion(null); route = "question" })
                    "questions" -> QuestionListScreen(vm) { vm.selectQuestion(it); route = "question" }
                    "question" -> QuestionEditor(vm) { route = "questions" }
                    "categories" -> CategoryScreen(vm)
                    "start" -> StudyStartScreen(vm) { route = "study" }
                    "study" -> StudyScreen(vm, onBack = { route = "library" }, onRestart = { route = "start" })
                    "import" -> ImportScreen(vm) { route = "library" }
                    "settings" -> SettingsScreen(vm)
                }
            }
        }
    }
}
