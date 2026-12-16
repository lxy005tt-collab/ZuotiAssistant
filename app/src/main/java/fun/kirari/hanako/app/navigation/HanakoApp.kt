package `fun`.kirari.hanako.app.navigation

import `fun`.kirari.hanako.feature.settings.ui.assistant.AssistantDetailScreen
import `fun`.kirari.hanako.feature.settings.ui.assistant.AssistantSettingsScreen
import `fun`.kirari.hanako.feature.settings.ui.automation.StaticVibrationSettingsScreen
import `fun`.kirari.hanako.feature.settings.ui.debug.DebugLogScreen
import `fun`.kirari.hanako.feature.home.ui.HanakoHomeScreen
import `fun`.kirari.hanako.feature.bank.QuestionBrowser
import `fun`.kirari.hanako.feature.bank.QuestionImportScreen
import `fun`.kirari.hanako.feature.home.ui.MainShellScreen
import `fun`.kirari.hanako.feature.home.ui.MainTopBar
import `fun`.kirari.hanako.feature.home.ui.Screen
import `fun`.kirari.hanako.feature.settings.ui.model.ModelSelectionDialogState
import `fun`.kirari.hanako.feature.settings.ui.model.ModelSelectionDialogs
import `fun`.kirari.hanako.feature.settings.ui.model.ModelSettingsScreen
import `fun`.kirari.hanako.feature.settings.presentation.ConnectionTestState
import `fun`.kirari.hanako.core.data.ModelPurpose
import `fun`.kirari.hanako.core.data.ModelSelection
import `fun`.kirari.hanako.core.data.modelSelectionFor
import `fun`.kirari.hanako.feature.history.presentation.HistoryDetailOperation
import `fun`.kirari.hanako.feature.home.presentation.LocalScrollToTopController
import `fun`.kirari.hanako.feature.home.presentation.rememberScrollToTopController
import `fun`.kirari.hanako.feature.settings.ui.provider.GenericProviderDetailScreen
import `fun`.kirari.hanako.feature.settings.ui.provider.ProviderDetailScreen
import `fun`.kirari.hanako.feature.settings.ui.provider.ProviderSettingsScreen
import `fun`.kirari.hanako.feature.settings.ui.search.WebSearchSettingsScreen
import `fun`.kirari.hanako.feature.settings.ui.settings.MoreSettingsScreen
import `fun`.kirari.hanako.feature.settings.ui.settings.SettingsMenuScreen
import `fun`.kirari.hanako.feature.settings.ui.update.AppUpdateDialog

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import `fun`.kirari.hanako.app.HanakoApplication
import `fun`.kirari.hanako.platform.capture.ScreenCaptureManager
import `fun`.kirari.hanako.platform.capture.ScreenCaptureStartResult
import `fun`.kirari.hanako.core.debug.AppDebugLogStore
import `fun`.kirari.hanako.core.data.availableProviders
import `fun`.kirari.hanako.platform.capture.CaptureLaunchMode
import `fun`.kirari.hanako.feature.overlay.state.OverlayRuntimeState
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import `fun`.kirari.hanako.feature.overlay.service.OverlayService
import `fun`.kirari.hanako.feature.history.ui.HistoryDetailScreen
import `fun`.kirari.hanako.feature.history.ui.HistorySubScreen
import `fun`.kirari.hanako.feature.history.ui.HistoryGroupDetailScreen
import `fun`.kirari.hanako.feature.history.ui.HistoryActionSheet
import `fun`.kirari.hanako.feature.history.ui.GroupPickerSheet
import `fun`.kirari.hanako.feature.history.ui.GroupNameDialog
import `fun`.kirari.hanako.feature.history.ui.ConfirmDialog
import `fun`.kirari.hanako.feature.history.ui.SelectionDock
import `fun`.kirari.hanako.core.data.historyMetadataFor
import `fun`.kirari.hanako.core.data.historyDisplayTitle
import `fun`.kirari.hanako.core.data.QuestionCardArtifact
import `fun`.kirari.hanako.core.model.loadHistoryBitmap
import `fun`.kirari.hanako.core.ui.image.ImagePreviewOverlay
import `fun`.kirari.hanako.core.ui.image.saveToPictures
import `fun`.kirari.hanako.core.ui.image.imageFailureMessage
import `fun`.kirari.hanako.core.ui.image.rememberGalleryWriteAccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HanakoApp(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsState()
    val debugEntries by AppDebugLogStore.entries.collectAsState()
    val appUpdateState by viewModel.appUpdateState.collectAsState()
    val context = LocalContext.current
    val overlayEnabled by OverlayRuntimeState.running.collectAsState()
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val openOverlayPermission = {
        context.startActivity(Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var modelSelectionDialogState by remember { mutableStateOf(ModelSelectionDialogState()) }
    var historyModelPickerResultId by rememberSaveable { mutableStateOf<String?>(null) }
    var historyQuoteFocused by remember { mutableStateOf(false) }
    var questionCardPreview by remember { mutableStateOf<QuestionCardArtifact?>(null) }
    val pageScope = rememberCoroutineScope()
    val host = androidx.compose.ui.platform.LocalView.current.rootView
        .findViewById<android.view.ViewGroup>(android.R.id.content)
    val galleryAccess = rememberGalleryWriteAccess()
    val previewQuestionCard: (String) -> Unit = { resultId ->
        pageScope.launch {
            viewModel.createQuestionCard(host, resultId).onSuccess { artifact ->
                questionCardPreview = artifact
                Toast.makeText(context, "长按保存", Toast.LENGTH_SHORT).show()
            }.onFailure { error ->
                Toast.makeText(context, error.imageFailureMessage("题卡生成失败，请重试"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val saveQuestionCards: (List<String>) -> Unit = { resultIds ->
        if (resultIds.isNotEmpty()) galleryAccess {
            pageScope.launch {
                var saved = 0
                val failures = mutableMapOf<String, Int>()
                fun failed(reason: String) { failures[reason] = (failures[reason] ?: 0) + 1 }
                for (id in resultIds) {
                    val card = viewModel.createQuestionCard(host, id)
                    val artifact = card.getOrNull()
                    if (artifact == null) {
                        failed(card.exceptionOrNull()?.imageFailureMessage("题卡生成失败") ?: "题卡生成失败")
                        continue
                    }
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        saveToPictures(context, "hanako_question_card_${artifact.id}.png") { out ->
                            java.io.File(artifact.path).inputStream().use { it.copyTo(out) }
                        }
                    }
                    result.onSuccess { saved++ }.onFailure { failed(it.imageFailureMessage("相册写入失败")) }
                }
                val receipt = buildString {
                    append("已保存 $saved 张图片")
                    failures.forEach { (reason, count) -> append("，$count 张$reason") }
                }
                Toast.makeText(context, receipt, Toast.LENGTH_LONG).show()
            }
        }
    }
    val providerModelsApi = remember { HanakoApplication.instance.container.providerModelsApi }
    val scrollToTopController = rememberScrollToTopController()

    LaunchedEffect(modelSelectionDialogState) {
        if (
            historyModelPickerResultId != null &&
            modelSelectionDialogState.providerPickerTarget == null &&
            modelSelectionDialogState.modelPickerTarget == null &&
            modelSelectionDialogState.customModelTarget == null &&
            modelSelectionDialogState.customModelDialogTitle == null
        ) {
            historyModelPickerResultId = null
        }
    }

    val mainPagerState = rememberPagerState(pageCount = { Screen.entries.size })
    var pageSwitchJob by remember { mutableStateOf<Job?>(null) }
    // The pager is the single source of truth for taps, swipes and back navigation.
    // A reverse tap interrupts the existing scroll from its current offset instead
    // of a second selected-page effect snapping it back mid-animation.
    val currentScreen by remember(mainPagerState) {
        derivedStateOf { Screen.entries[mainPagerState.targetPage] }
    }
    fun selectScreen(screen: Screen) {
        // Also cancel a request still waiting for the first layout/frame, even
        // when the reverse target is the page currently nearest the snap point.
        pageSwitchJob?.cancel()
        pageSwitchJob = pageScope.launch {
            mainPagerState.animateScrollToPage(screen.ordinal,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
    }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Reserve identical chrome even before NavHost publishes its first entry.
    // Otherwise the first frame resizes both pages as the bottom bar appears.
    val mainShellVisible = currentRoute == null || currentRoute == ROUTE_HOME_SHELL
    val chromeColors = MaterialTheme.colorScheme
    val topBarScrollToTopEnabled = scrollToTopController.canScrollToTop(currentRoute)

    LaunchedEffect(currentRoute) {
        if (currentRoute?.startsWith("$ROUTE_HANAKO_HISTORY_DETAIL/") != true) {
            historyQuoteFocused = false
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = currentRoute == ROUTE_HOME_SHELL && currentScreen == Screen.Settings) {
        selectScreen(Screen.Hanako)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(chromeColors.background)
    ) {
        Scaffold(
            modifier = if (historyQuoteFocused) Modifier.blur(1.5.dp) else Modifier,
            topBar = {
                MaterialTheme(colorScheme = chromeColors) {
                    if (mainShellVisible) {
                        MainTopBar(
                            updateAvailable = appUpdateState.availableUpdate != null,
                            onShowUpdate = viewModel::showUpdateDialog
                        )
                    } else CenterAlignedTopAppBar(
                        modifier = Modifier
                            .then(if (topBarScrollToTopEnabled) {
                                Modifier.clickable { scrollToTopController.scrollToTop(currentRoute) }
                            } else Modifier),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    if (currentRoute?.startsWith("$ROUTE_HANAKO_HISTORY_GROUP_DETAIL/") == true) {
                                        val groupId = backStackEntry?.arguments?.getString(ARG_GROUP_ID)
                                        settings.historyGroups.firstOrNull { it.id == groupId }?.name ?: "分组"
                                    } else if (currentRoute == ROUTE_QUESTION_BANK && viewModel.questionBrowser.selectedId != null) {
                                        "题目详情"
                                    } else appTitle(currentRoute, currentScreen),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        navigationIcon = {
                            if (currentRoute != null && currentRoute != ROUTE_HOME_SHELL) {
                                IconButton(onClick = {
                                    if (currentRoute != ROUTE_QUESTION_BANK || !viewModel.questionBrowser.back()) {
                                        navController.popBackStack()
                                    }
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = Color.Transparent
                        )
                    )
                }
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = mainShellVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    MaterialTheme(colorScheme = chromeColors) {
                        NavigationBar(containerColor = chromeColors.surface, tonalElevation = 0.dp) {
                            Screen.entries.forEach { screen ->
                                NavigationBarItem(
                                    selected = currentScreen == screen,
                                    onClick = { selectScreen(screen) },
                                    icon = { Icon(screen.icon, contentDescription = screen.title) },
                                    label = { Text(screen.title) }
                                )
                            }
                        }
                    }
                }
            },
            containerColor = chromeColors.background,
            contentColor = chromeColors.onBackground
        ) { padding ->
            CompositionLocalProvider(LocalScrollToTopController provides scrollToTopController) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME_SHELL,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(chromeColors.background)
                        .padding(padding),
                    enterTransition = {
                        slideInHorizontally { it } + fadeIn()
                    },
                    exitTransition = {
                        slideOutHorizontally { -it / 2 } + fadeOut()
                    },
                    popEnterTransition = {
                        slideInHorizontally { -it / 2 } + fadeIn()
                    },
                    popExitTransition = {
                        slideOutHorizontally { it }
                    }
                ) {
                    composable(ROUTE_HOME_SHELL) {
                        MainShellScreen(
                            pagerState = mainPagerState,
                            hanakoContent = {
                                HanakoHomeScreen(
                                    onOpenQuestionBank = {
                                        viewModel.questionBrowser.reset()
                                        navController.navigate(ROUTE_QUESTION_BANK)
                                    },
                                    onToggleStealth = viewModel::setOverlayStealthEnabled,
                                    settings = settings,
                                    overlayEnabled = overlayEnabled,
                                    hasOverlayPermission = hasOverlayPermission,
                                    onOpenOverlayPermission = openOverlayPermission,
                                    onToggleOverlay = { enabled ->
                                        if (enabled) {
                                            when (
                                                val result = ScreenCaptureManager.requestStart(
                                                    context = context,
                                                    method = settings.screenCaptureMethod,
                                                    launchMode = CaptureLaunchMode.NORMAL
                                                )
                                            ) {
                                                ScreenCaptureStartResult.Started -> Unit
                                                is ScreenCaptureStartResult.UserActionRequired -> {
                                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                                }
                                                is ScreenCaptureStartResult.Failed -> {
                                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            context.stopService(Intent(context, OverlayService::class.java))
                                            ScreenCaptureManager.stop(context, settings.screenCaptureMethod)
                                        }
                                    },
                                    onSelectRoute = viewModel::setRoute,
                                    onSelectCaptureMethod = { method ->
                                        if (method != settings.screenCaptureMethod) {
                                            context.stopService(Intent(context, OverlayService::class.java))
                                            ScreenCaptureManager.stop(context, settings.screenCaptureMethod)
                                            viewModel.setScreenCaptureMethod(method)
                                        }
                                    }
                                )
                            },
                            settingsContent = {
                                SettingsMenuScreen(
                                    onNavigateHistory = { navController.navigate(ROUTE_HANAKO_HISTORY) },
                                    onNavigateProvider = { navController.navigate(ROUTE_SETTINGS_PROVIDER) },
                                    onNavigateModel = { navController.navigate(ROUTE_SETTINGS_MODEL) },
                                    onNavigateWebSearch = { navController.navigate(ROUTE_SETTINGS_WEB_SEARCH) },
                                    onNavigateAssistant = { navController.navigate(ROUTE_SETTINGS_ASSISTANT) },
                                    onNavigateMore = { navController.navigate(ROUTE_SETTINGS_MORE) },
                                    onNavigateDebugLogs = { navController.navigate(ROUTE_SETTINGS_DEBUG_LOGS) }
                                )
                            }
                        )
                    }
                    composable(ROUTE_QUESTION_BANK) {
                        val browser = viewModel.questionBrowser
                        BackHandler(enabled = browser.canGoBack) { browser.back() }
                        QuestionBrowser(
                            state = browser,
                            settings = settings,
                            onImport = { navController.navigate(ROUTE_QUESTION_IMPORT) },
                            onOpenHistory = { navController.navigate(historyDetailRoute(it)) }
                        )
                    }
                    composable(ROUTE_QUESTION_IMPORT) {
                        QuestionImportScreen(viewModel.questionBrowser.repository, viewModel.questionBrowser.category) {
                            viewModel.questionBrowser.reset()
                            navController.popBackStack()
                        }
                    }
                    composable(ROUTE_HANAKO_HISTORY) {
                        val mergedHistory by viewModel.mergedHistory.collectAsState()
                        HistorySubScreen(
                            scrollRoute = ROUTE_HANAKO_HISTORY,
                            settings = settings,
                            history = mergedHistory,
                            onClearHistory = viewModel::clearHistory,
                            onDeleteHistoryItem = viewModel::deleteHistoryItem,
                            onOpenHistoryDetail = { resultId ->
                                navController.navigate(historyDetailRoute(resultId))
                            },
                            onCreateGroup = viewModel::createHistoryGroup,
                            onRenameGroup = viewModel::renameHistoryGroup,
                            onDeleteGroup = viewModel::deleteHistoryGroup,
                            onSetGroups = viewModel::setHistoryGroups,
                            onSetMarkerColor = viewModel::setHistoryMarkerColor,
                            onCreateQuestionCard = { result -> previewQuestionCard(result.id) },
                            onCreateQuestionCards = { results -> saveQuestionCards(results.map { it.id }) },
                            onOpenGroup = { groupId -> navController.navigate(historyGroupDetailRoute(groupId)) }
                        )
                    }
                    composable(ROUTE_HANAKO_HISTORY_GROUP_DETAIL_PATTERN) { entry ->
                        val groupId = entry.arguments?.getString(ARG_GROUP_ID) ?: return@composable
                        val mergedHistory by viewModel.mergedHistory.collectAsState()
                        var actionTargetId by remember { mutableStateOf<String?>(null) }
                        var groupPickerTargetIds by remember { mutableStateOf<Set<String>?>(null) }
                        var deleteTargetIds by remember { mutableStateOf<Set<String>?>(null) }
                        var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
                        var selectionMode by remember { mutableStateOf(false) }
                        var previewId by remember { mutableStateOf<String?>(null) }
                        var showCreateGroup by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxSize()) {
                            HistoryGroupDetailScreen(
                                groupId = groupId,
                                history = mergedHistory,
                                settings = settings,
                                selectedIds = selectedIds,
                                selectionMode = selectionMode,
                                previewId = previewId,
                                onOpenHistoryDetail = { resultId -> navController.navigate(historyDetailRoute(resultId)) },
                                onToggleSelection = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                                onLongPress = { result ->
                                    if (selectionMode) previewId = result.id else actionTargetId = result.id
                                },
                                onDismissPreview = { previewId = null }
                            )
                            if (selectionMode) {
                                SelectionDock(
                                    selectedCount = selectedIds.size,
                                    onMove = { groupPickerTargetIds = selectedIds },
                                    onColor = { color -> viewModel.setHistoryMarkerColor(selectedIds, color) {} },
                                    onCreateCard = { saveQuestionCards(selectedIds.toList()) },
                                    onDelete = { deleteTargetIds = selectedIds }
                                )
                            }
                        }
                        val actionTarget = mergedHistory.firstOrNull { it.id == actionTargetId }
                        if (actionTarget != null) {
                            HistoryActionSheet(
                                result = actionTarget,
                                selectedColor = settings.historyMetadataFor(actionTarget).markerColor,
                                onDismiss = { actionTargetId = null },
                                onMove = { groupPickerTargetIds = setOf(actionTarget.id); actionTargetId = null },
                                onColor = { color -> viewModel.setHistoryMarkerColor(setOf(actionTarget.id), color) {}; actionTargetId = null },
                                onMultiSelect = { selectionMode = true; selectedIds = setOf(actionTarget.id); actionTargetId = null },
                                onCreateCard = { previewQuestionCard(actionTarget.id); actionTargetId = null },
                                onDelete = { deleteTargetIds = setOf(actionTarget.id); actionTargetId = null }
                            )
                        }
                        groupPickerTargetIds?.let { targetIds ->
                            GroupPickerSheet(
                                groups = settings.historyGroups,
                                initial = targetIds.flatMap { id -> mergedHistory.firstOrNull { it.id == id }?.let(settings::historyMetadataFor)?.groupIds.orEmpty() }.toSet(),
                                onDismiss = { groupPickerTargetIds = null },
                                onConfirm = { groupIds ->
                                    viewModel.setHistoryGroups(targetIds, groupIds) {
                                        groupPickerTargetIds = null
                                        selectedIds = emptySet()
                                        selectionMode = false
                                    }
                                },
                                onCreateGroup = { showCreateGroup = true }
                            )
                        }
                        if (showCreateGroup) {
                            GroupNameDialog("新建分组", onDismiss = { showCreateGroup = false }) { name ->
                                viewModel.createHistoryGroup(name) { showCreateGroup = false }
                            }
                        }
                        deleteTargetIds?.let { ids ->
                            ConfirmDialog(
                                title = "删除历史记录",
                                message = if (ids.size == 1) {
                                    mergedHistory.firstOrNull { it.id in ids }?.let { "确认删除 ${settings.historyDisplayTitle(it)}？" } ?: "确认删除这条记录？"
                                } else "确认删除 ${ids.size} 条历史记录？",
                                onDismiss = { deleteTargetIds = null },
                                onConfirm = {
                                    ids.forEach(viewModel::deleteHistoryItem)
                                    deleteTargetIds = null
                                    selectedIds = emptySet()
                                    selectionMode = false
                                }
                            )
                        }
                    }
                    composable(ROUTE_HANAKO_HISTORY_DETAIL_PATTERN) { entry ->
                        val resultId = entry.arguments?.getString(ARG_HISTORY_ID)
                        val detailStates by viewModel.historyDetailStates.collectAsState()
                        val detailState = resultId?.let(detailStates::get)
                        val operation = detailState?.operation
                        val conversationModelPurpose = detailState?.conversationModelPurpose
                        `fun`.kirari.hanako.core.ui.theme.AnswerTextSize(settings.floatingWindow.answerTextSizeSp) {
                        HistoryDetailScreen(
                            scrollRoute = ROUTE_HANAKO_HISTORY_DETAIL_PATTERN,
                            result = detailState?.result,
                            regenerating = operation is HistoryDetailOperation.RegeneratingInitialAnswer,
                            chatSending = operation is HistoryDetailOperation.SendingFollowUp,
                            runningAnswerVersionIndex =
                                (operation as? HistoryDetailOperation.RegeneratingInitialAnswer)?.answerVersionIndex,
                            conversationModelLabel = detailState?.conversationModelLabel ?: "选择模型",
                            onRegenerate = { viewModel.regenerateHistoryResult(it.id) },
                            onSendFollowUp = { prompt, quotedFragments ->
                                resultId?.let { viewModel.sendHistoryFollowUp(it, prompt, quotedFragments) }
                            },
                            onSelectConversationModel = {
                                if (resultId != null && conversationModelPurpose != null) {
                                    historyModelPickerResultId = resultId
                                    modelSelectionDialogState = ModelSelectionDialogState(
                                        providerPickerTarget = conversationModelPurpose
                                    )
                                }
                            },
                            onRetryFollowUp = {
                                resultId?.let { viewModel.retryLatestHistoryFollowUp(it) }
                            },
                            onBlockFocusChanged = { historyQuoteFocused = it }
                        )
                        }
                    }
                    composable(ROUTE_SETTINGS_PROVIDER) {
                        ProviderSettingsScreen(
                            scrollRoute = ROUTE_SETTINGS_PROVIDER,
                            settings = settings,
                            onAddProvider = viewModel::addProvider,
                            onDeleteProvider = viewModel::deleteProvider,
                            onOpenProvider = { providerId ->
                                viewModel.selectProvider(providerId)
                                navController.navigate(providerDetailRoute(providerId))
                            }
                        )
                    }
                    composable(ROUTE_SETTINGS_PROVIDER_DETAIL_PATTERN) { entry ->
                        val providerId = entry.arguments?.getString(ARG_PROVIDER_ID)
                        val provider = settings.availableProviders().firstOrNull { it.id == providerId }
                        if (provider != null) {
                        val connectionTestStates by viewModel.connectionTestManager.states.collectAsState()
                        val connectionTestState = connectionTestStates[provider.id] ?: ConnectionTestState()
                        ProviderDetailScreen(
                            provider = provider,
                            connectionTestState = connectionTestState,
                            onUpdateProvider = viewModel::updateProvider,
                            onViewModels = {
                                modelSelectionDialogState = modelSelectionDialogState.copy(
                                    providerModelsPreviewId = provider.id
                                )
                            },
                            onTestConnection = viewModel::testProviderConnection,
                            onClearConnectionTest = { viewModel.resetConnectionTest(provider.id) }
                        )
                    } else {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    }
                    }
                    composable(ROUTE_SETTINGS_MODEL) {
                        ModelSettingsScreen(
                            settings = settings,
                            onReasoningEffortChange = viewModel::setReasoningEffort,
                            onClearModel = { viewModel.updateModelSelection(it, ModelSelection()) },
                            onClearBackup = { viewModel.setBackupModel(it, ModelSelection()) },
                            onPickBackup = {
                                modelSelectionDialogState = ModelSelectionDialogState(providerPickerTarget = it, pickingBackup = true)
                            },
                            onPickModel = {
                                modelSelectionDialogState = ModelSelectionDialogState(
                                    providerPickerTarget = it
                                )
                            }
                        )
                    }
                    composable(ROUTE_SETTINGS_WEB_SEARCH) {
                        val webSearchQuotaState by viewModel.webSearchQuotaState.collectAsState()
                        WebSearchSettingsScreen(
                            webSearchSettings = settings.webSearch,
                            webSearchQuotaState = webSearchQuotaState,
                            onUpdateWebSearchSettings = { transform ->
                                viewModel.updateWebSearchSettings(transform)
                            },
                            onQueryWebSearchQuota = viewModel::queryWebSearchQuota,
                            onResetWebSearchQuotaState = viewModel::resetWebSearchQuotaState
                        )
                    }
                    composable(ROUTE_SETTINGS_ASSISTANT) {
                        AssistantSettingsScreen(
                            settings = settings,
                            onAddAssistant = viewModel::addAssistant,
                            onDeleteAssistant = viewModel::deleteAssistant,
                            onSelectAssistant = viewModel::selectAssistant,
                            onOpenAssistant = { assistantId ->
                                navController.navigate(assistantDetailRoute(assistantId))
                            }
                        )
                    }
                    composable(ROUTE_SETTINGS_ASSISTANT_DETAIL_PATTERN) { entry ->
                        val assistantId = entry.arguments?.getString(ARG_ASSISTANT_ID)
                        val assistant = settings.assistants.firstOrNull { it.id == assistantId }
                        if (assistant != null) {
                            AssistantDetailScreen(
                                assistant = assistant,
                                onUpdateAssistant = viewModel::updateAssistant
                            )
                        } else {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        }
                    }
                    composable(ROUTE_SETTINGS_MORE) {
                        MoreSettingsScreen(
                            scrollRoute = ROUTE_SETTINGS_MORE,
                            onOpenOverlayPermission = openOverlayPermission,
                            floatingWindowSettings = settings.floatingWindow,
                            completionNotifications = settings.automation.completionNotificationEnabled,
                            onCompletionNotifications = { enabled ->
                                viewModel.updateAutomationSettings { it.copy(completionNotificationEnabled = enabled) }
                            },
                            onUpdateFloatingWindowSettings = viewModel::updateFloatingWindowSettings,
                        )
                    }
                    composable(ROUTE_SETTINGS_STATIC_VIBRATION) {
                        StaticVibrationSettingsScreen(
                            automationSettings = settings.automation,
                            onUpdateSettings = { transform ->
                                viewModel.updateAutomationSettings(transform)
                            }
                        )
                    }
                    composable(ROUTE_SETTINGS_DEBUG_LOGS) {
                        DebugLogScreen(
                            onClearLogs = viewModel::clearDebugLogs
                        )
                    }
                }
            }
        }
    }

    questionCardPreview?.let { artifact ->
        val bitmap = androidx.compose.runtime.key(artifact.path) {
            androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    artifact.path.loadHistoryBitmap()
                }
                if (value == null) {
                    Toast.makeText(context, "题目卡片预览失败", Toast.LENGTH_SHORT).show()
                    questionCardPreview = null
                }
            }.value
        }
        if (bitmap != null) {
            ImagePreviewOverlay(
                visible = true,
                bitmap = bitmap,
                fileName = "hanako_question_card_${artifact.id}",
                onDismiss = { questionCardPreview = null }
            )
        }
    }

    fun saveBackup(purpose: ModelPurpose, selection: ModelSelection, favorite: Boolean = false) {
        if (settings.modelSelectionFor(purpose) == selection.copy(model = selection.model.trim())) {
            Toast.makeText(context, "请为备用模型选择不同的模型或提供方", Toast.LENGTH_SHORT).show()
        } else {
            viewModel.setBackupModel(purpose, selection, favorite)
        }
    }

    ModelSelectionDialogs(
        state = modelSelectionDialogState,
        settings = settings,
        debugEntries = debugEntries,
        context = context,
        onStateChange = { modelSelectionDialogState = it },
        onUpdateModelSelection = { purpose, selection ->
            val resultId = historyModelPickerResultId
            if (modelSelectionDialogState.pickingBackup) {
                saveBackup(purpose, selection)
            } else if (resultId != null) {
                viewModel.selectHistoryConversationModel(resultId, selection)
                historyModelPickerResultId = null
            } else {
                viewModel.updateModelSelection(purpose, selection)
            }
        },
        onUpdateModelSelectionWithFavorite = { purpose, selection, favoriteModel ->
            val resultId = historyModelPickerResultId
            if (modelSelectionDialogState.pickingBackup) {
                saveBackup(purpose, selection, favoriteModel)
            } else if (resultId != null) {
                viewModel.selectHistoryConversationModel(
                    resultId = resultId,
                    selection = selection,
                    addToFavorites = favoriteModel
                )
                historyModelPickerResultId = null
            } else {
                viewModel.updateModelSelectionWithFavorite(purpose, selection, favoriteModel)
            }
        },
        onToggleFavoriteModel = viewModel::toggleFavoriteModel,
        onSyncLocalOcrInstallation = viewModel::syncLocalOcrInstallation,
        providerModelsApi = providerModelsApi
    )

    val availableUpdate = appUpdateState.availableUpdate
    if (availableUpdate != null && appUpdateState.dialogVisible) {
        AppUpdateDialog(
            update = availableUpdate,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun UpgradeIconButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(20.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = "查看更新",
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
