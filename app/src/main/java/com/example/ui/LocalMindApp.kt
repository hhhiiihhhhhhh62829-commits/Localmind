package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.DownloadStatus
import com.example.ui.screens.InferenceSettingsSheet
import com.example.ui.screens.ModelHubScreen
import com.example.ui.screens.OnboardingHardwareScreen
import com.example.ui.screens.OfflineChatScreen
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextMuted

object LocalMindRoutes {
    const val HARDWARE = "hardware_check"
    const val MODELS = "model_hub"
    const val CHAT = "offline_chat"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun LocalMindApp(
    viewModel: LocalMindViewModel = viewModel()
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val hardware by viewModel.hardwareInfo.collectAsStateWithLifecycle()
    val models by viewModel.modelStates.collectAsStateWithLifecycle()
    val activeModelSpec by viewModel.activeChatModelSpec.collectAsStateWithLifecycle()
    val loadedModel by viewModel.loadedModel.collectAsStateWithLifecycle()
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val liveGeneration by viewModel.liveGeneration.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedHubFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.hubSearchQuery.collectAsStateWithLifecycle()
    val storageWarning by viewModel.storageWarning.collectAsStateWithLifecycle()
    val isImportingFile by viewModel.isImportingFile.collectAsStateWithLifecycle()
    val importFeedback by viewModel.importFeedback.collectAsStateWithLifecycle()
    val isModelLoading by viewModel.isModelLoading.collectAsStateWithLifecycle()
    val modelLoadError by viewModel.modelLoadError.collectAsStateWithLifecycle()

    var showSettingsSheet by remember { mutableStateOf(false) }

    val downloadedModels = remember(models) {
        models.filter { it.status == DownloadStatus.COMPLETED }
    }

    val tabs = remember {
        listOf(
            NavTab(
                route = LocalMindRoutes.HARDWARE,
                label = "Device",
                selectedIcon = Icons.Rounded.Memory,
                unselectedIcon = Icons.Outlined.Memory,
                testTag = "nav_tab_device"
            ),
            NavTab(
                route = LocalMindRoutes.MODELS,
                label = "Models",
                selectedIcon = Icons.Rounded.Dns,
                unselectedIcon = Icons.Outlined.Dns,
                testTag = "nav_tab_models"
            ),
            NavTab(
                route = LocalMindRoutes.CHAT,
                label = "Chat",
                selectedIcon = Icons.Rounded.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                testTag = "nav_tab_chat"
            )
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianCard,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Emerald400,
                                    selectedTextColor = Emerald400,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianCard
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Emerald400,
                                    selectedTextColor = Emerald400,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LocalMindRoutes.HARDWARE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(LocalMindRoutes.HARDWARE) {
                        OnboardingHardwareScreen(
                            hardware = hardware,
                            onRefreshHardware = { viewModel.refreshHardware() },
                            onExploreModelHub = {
                                viewModel.completeOnboarding()
                                navigateToTab(LocalMindRoutes.MODELS)
                            },
                            onOpenChat = {
                                viewModel.completeOnboarding()
                                navigateToTab(LocalMindRoutes.CHAT)
                            }
                        )
                    }

                    composable(LocalMindRoutes.MODELS) {
                        ModelHubScreen(
                            models = models,
                            hardware = hardware,
                            selectedFilter = selectedFilter,
                            searchQuery = searchQuery,
                            storageWarning = storageWarning,
                            isImportingFile = isImportingFile,
                            importFeedback = importFeedback,
                            onSelectFilter = { viewModel.setHubFilter(it) },
                            onSearchQueryChange = { viewModel.setHubSearchQuery(it) },
                            onDismissStorageWarning = { viewModel.dismissStorageWarning() },
                            onDismissImportFeedback = { viewModel.dismissImportFeedback() },
                            onAddCustomUrl = { url, name -> viewModel.addAndDownloadCustomUrl(url, name) },
                            onImportLocalFile = { uri -> viewModel.importLocalGgufFile(uri) },
                            onDownloadOrResume = { viewModel.startOrResumeDownload(it) },
                            onPauseDownload = { viewModel.pauseDownload(it) },
                            onDeleteModel = { viewModel.deleteModel(it) },
                            onLoadAndOpenChat = { downloaded ->
                                viewModel.loadDownloadedModel(downloaded)
                                navigateToTab(LocalMindRoutes.CHAT)
                            }
                        )
                    }

                    composable(LocalMindRoutes.CHAT) {
                        LaunchedEffect(Unit) {
                            viewModel.ensureReadyForChat()
                        }
                        OfflineChatScreen(
                            activeModelSpec = activeModelSpec,
                            isDownloadedModelLoaded = loadedModel != null,
                            isModelLoading = isModelLoading,
                            modelError = modelLoadError,
                            downloadedModels = downloadedModels,
                            threads = threads,
                            activeThreadId = activeThreadId,
                            messages = messages,
                            liveMetrics = liveGeneration,
                            onDismissModelError = { viewModel.dismissModelError() },
                            onSelectModel = { viewModel.loadDownloadedModel(it) },
                            onActivatePreviewEngine = { viewModel.activatePreviewEngine() },
                            onGoToModelHub = { navigateToTab(LocalMindRoutes.MODELS) },
                            onNewChat = { viewModel.startNewChat() },
                            onSelectThread = { viewModel.selectThread(it) },
                            onDeleteThread = { viewModel.deleteThread(it) },
                            onSendMessage = { viewModel.sendMessage(it) },
                            onStopGenerating = { viewModel.stopGeneration() },
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        InferenceSettingsSheet(
            settings = settings,
            hardware = hardware,
            onSaveSettings = { viewModel.updateSettings(it) },
            onResetRecommended = { viewModel.resetSettingsToRecommended() },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
