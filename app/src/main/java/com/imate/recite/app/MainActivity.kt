package com.imate.recite.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.imate.recite.core.domain.BankKind
import com.imate.recite.core.domain.ThemeMode
import com.imate.recite.core.ui.IMateTheme
import com.imate.recite.core.ui.SegmentedOptions
import com.imate.recite.feature.importer.ImportScreen
import com.imate.recite.feature.library.*
import com.imate.recite.feature.settings.SettingsScreen
import com.imate.recite.feature.study.StudyScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val preferences by vm.preferences.collectAsStateWithLifecycle()
            val dark = when (preferences.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            IMateTheme(dark) { IMateApp(vm) }
        }
    }
}

private enum class Route(val title: String) {
    LIBRARY("IMate"), IMPORT("导入资料"), SETTINGS("设置"), QUESTIONS("题目列表"),
    QUESTION("题目编辑"), CATEGORIES("分类管理"), START("开始背诵"), STUDY("背诵练习")
}

private val destinations = listOf(
    Triple(Route.LIBRARY, "题库", Icons.AutoMirrored.Outlined.MenuBook),
    Triple(Route.IMPORT, "导入", Icons.Outlined.UploadFile),
    Triple(Route.SETTINGS, "设置", Icons.Outlined.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IMateApp(vm: MainViewModel) {
    var route by rememberSaveable { mutableStateOf(Route.LIBRARY) }
    var projectTab by rememberSaveable { mutableStateOf(false) }
    var studyProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var importProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val filter by vm.filter.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val round by vm.round.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val screenState = rememberSaveableStateHolder()
    val mainDestination = destinations.any { it.first == route }
    val title = if (route == Route.QUESTIONS && filter.kind == BankKind.PROJECT) {
        projects.find { it.id == filter.category }?.name ?: "项目题库"
    } else route.title

    fun back() {
        route = when (route) {
            Route.QUESTION -> Route.QUESTIONS
            Route.STUDY -> Route.START
            Route.START -> if (studyProjectId != null) Route.QUESTIONS else Route.LIBRARY
            else -> Route.LIBRARY
        }
    }

    BackHandler(!mainDestination) { back() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            if (vm.message.value == it) vm.message.value = null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
                        color = if (route == Route.LIBRARY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                    navigationIcon = {
                        if (!mainDestination) IconButton(::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                    },
                    actions = {
                        if (route == Route.LIBRARY && !projectTab) {
                            IconButton({ route = Route.CATEGORIES }) { Icon(Icons.Outlined.Tune, "管理分类") }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
                if (busy && route != Route.SETTINGS) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
        },
        bottomBar = {
            if (mainDestination) AppNavigation(route) {
                if (it == Route.IMPORT) importProjectId = null
                route = it
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                if (route == Route.LIBRARY) {
                    SegmentedOptions(listOf(false, true), projectTab, { if (it) "项目八股" else "通用八股" },
                        { projectTab = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                when (route) {
                    Route.LIBRARY -> screenState.SaveableStateProvider("library-$projectTab") {
                        if (projectTab) {
                            ProjectLibraryScreen(vm) { id ->
                                vm.filter.value = QuestionFilter(category = id, kind = BankKind.PROJECT)
                                route = Route.QUESTIONS
                            }
                        } else {
                            LibraryScreen(vm, onQuestions = { category, status ->
                                vm.filter.value = QuestionFilter(category, status)
                                route = Route.QUESTIONS
                            }, onStudy = {
                                studyProjectId = null
                                route = Route.START
                            }, onAdd = {
                                vm.filter.value = QuestionFilter()
                                vm.selectQuestion(null)
                                route = Route.QUESTION
                            })
                        }
                    }
                    Route.QUESTIONS -> QuestionListScreen(vm, onStudy = {
                        studyProjectId = filter.category
                        route = Route.START
                    }, onImport = {
                        importProjectId = filter.category
                        route = Route.IMPORT
                    }) { vm.selectQuestion(it); route = Route.QUESTION }
                    Route.QUESTION -> QuestionEditor(vm) { route = Route.QUESTIONS }
                    Route.CATEGORIES -> CategoryScreen(vm)
                    Route.START -> key(studyProjectId) { StudyStartScreen(vm, studyProjectId) { route = Route.STUDY } }
                    Route.STUDY -> StudyScreen(vm, onBack = { route = Route.LIBRARY }, onRestart = {
                        studyProjectId = round?.categoryId?.takeIf { round?.bankKind == BankKind.PROJECT }
                        route = Route.START
                    })
                    Route.IMPORT -> ImportScreen(vm, importProjectId) { route = Route.LIBRARY }
                    Route.SETTINGS -> SettingsScreen(vm)
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(route: Route, navigate: (Route) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .padding(horizontal = 12.dp, vertical = 5.dp).selectableGroup()) {
                destinations.forEach { (destination, label, icon) ->
                    val selected = destination == route
                    val tint = if (selected) colors.primary else colors.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).heightIn(min = 54.dp).clip(MaterialTheme.shapes.small)
                            .selectable(selected, role = Role.Tab, onClick = { navigate(destination) })
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(48.dp, 28.dp).clip(MaterialTheme.shapes.extraSmall)
                            .background(if (selected) colors.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center) {
                            Icon(icon, null, Modifier.size(21.dp), tint = tint)
                        }
                        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
                    }
                }
            }
        }
    }
}
