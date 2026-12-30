package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOutUser
import com.example.core.configureAppCheck
import com.example.data.CineAiRepository
import com.example.data.CineFirestoreRepository
import com.example.data.OfflineRenderEngine
import com.example.ui.StudioViewModel
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.RendersScreen
import com.example.ui.screens.StorageScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.Cine3DStudioTheme
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.collectLatest

private enum class StudioTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    STUDIO("Studio", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio"),
    PROJECTS("Proyek", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_projects"),
    RENDERS("Render", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_renders"),
    STORAGE("Memori", Icons.Rounded.Storage, Icons.Outlined.Storage, "nav_storage")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF07090E.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF0D111A.toInt())
        )

        setContent {
            Cine3DStudioTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianVoid
                ) {
                    Cine3DAppRoot()
                }
            }
        }
    }
}

@Composable
private fun Cine3DAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedStudioHost(
                uid = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioHost(
    uid: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current.applicationContext
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(activityContext) { CredentialManager.create(activityContext) }

    val viewModel: StudioViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                StudioViewModel(
                    userId = uid,
                    aiRepo = CineAiRepository(),
                    firestoreRepo = CineFirestoreRepository(context),
                    renderEngine = OfflineRenderEngine(context)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val rendersState by viewModel.rendersState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(StudioTab.STUDIO) }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(projectsState, rendersState) {
        viewModel.refreshStorageMetrics()
    }

    BackHandler(enabled = activeTab != StudioTab.STUDIO) {
        activeTab = StudioTab.STUDIO
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianCard,
                        contentColor = TextPrimary,
                        actionColor = CyanElectric
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 2.dp
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanElectric.copy(alpha = 0.14f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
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
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(Modifier.height(12.dp))
                        StudioTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanElectric.copy(alpha = 0.14f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                // Keep StudioScreen mounted so WebGlViewport stays ready for deterministic frame capture during background MP4 export!
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    StudioScreen(
                        state = uiState,
                        viewModel = viewModel,
                        onNavigateToRenders = { activeTab = StudioTab.RENDERS },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeTab == StudioTab.STUDIO) 1f else 0f)
                            .alpha(if (activeTab == StudioTab.STUDIO) 1f else 0f)
                    )

                    if (activeTab != StudioTab.STUDIO) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .background(ObsidianVoid)
                        ) {
                            when (activeTab) {
                                StudioTab.PROJECTS -> ProjectsScreen(
                                    projectsState = projectsState,
                                    onOpenProject = { proj ->
                                        viewModel.openProject(proj)
                                        activeTab = StudioTab.STUDIO
                                    },
                                    onDeleteProject = { id -> viewModel.deleteProject(id) },
                                    onSelectStarterPreset = { preset ->
                                        viewModel.selectPreset(preset)
                                        activeTab = StudioTab.STUDIO
                                    }
                                )
                                StudioTab.RENDERS -> RendersScreen(
                                    rendersState = rendersState,
                                    renderProgress = uiState.renderProgress,
                                    renderEngine = viewModel.renderEngine,
                                    onSaveToGallery = viewModel::saveRenderToGallery,
                                    onArchive = viewModel::archiveRender,
                                    onDelete = viewModel::deleteRender,
                                    onReloadRecipe = { rec ->
                                        viewModel.loadRenderRecipeInStudio(rec)
                                        activeTab = StudioTab.STUDIO
                                    }
                                )
                                StudioTab.STORAGE -> StorageScreen(
                                    userEmail = userEmail,
                                    userDisplayName = userDisplayName,
                                    breakdown = uiState.storageBreakdown,
                                    preferences = uiState.preferences,
                                    onClearCache = viewModel::clearFrameCache,
                                    onArchiveAll = viewModel::archiveAllLocalRenders,
                                    onUpdateBudgetMb = { mb -> viewModel.updatePreferences(budgetMb = mb) },
                                    onToggleAutoClean = { v -> viewModel.updatePreferences(autoCleanCache = v) },
                                    onToggleOfflineOnly = { v -> viewModel.updatePreferences(offlineOnlyMode = v) },
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                                StudioTab.STUDIO -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}
