package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CatchingPokemon
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.ScanTraceStore
import com.example.data.ai.WildlifeAiService
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.firebase.signOutTrainer
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.repository.WildDexRepository
import com.example.data.sync.FirestoreWildDexGateway
import com.example.ui.components.ContextualAuthPromptDialog
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.navigation.Screen
import com.example.ui.screens.DetailsPagerScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.PrimaryTabsPager
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.WildDexScreen
import com.example.ui.theme.AppTheme
import com.example.ui.theme.WildDexCrimson
import com.example.ui.theme.WildDexCrimsonSoft
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WildDexViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        ScanTraceStore.init(applicationContext)

        enableEdgeToEdge()
        setContent {
            AppTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    WildDexApp(
        currentUserId = currentUser?.uid,
        trainerEmail = currentUser?.email,
        onSignOut = {
            signOutTrainer(
                credentialManager = CredentialManager.create(context),
                scope = scope
            )
        }
    )
}

@Composable
fun WildDexApp(
    currentUserId: String?,
    trainerEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: WildDexViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val appContext = app.applicationContext
                val localDatabase = WildDexDatabase.getInstance(appContext)
                val localSightingsStore = LocalSightingsStore(localDatabase)
                val localPreferencesStore = LocalPreferencesStore.getInstance(appContext)
                val databaseId = appContext.getString(R.string.firestore_database_id)
                val cloudGateway = FirestoreWildDexGateway(
                    firestore = FirebaseFirestore.getInstance(databaseId),
                    auth = Firebase.auth
                )
                val visionPackManager = OfflineVisionPackManager(appContext)
                WildDexViewModel(
                    repository = WildDexRepository(
                        localSightingsStore = localSightingsStore,
                        localPreferencesStore = localPreferencesStore,
                        cloudGateway = cloudGateway,
                        appContext = appContext
                    ),
                    aiService = WildlifeAiService(appContext, visionPackManager),
                    visionPackManager = visionPackManager,
                    initialUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    var previousUserId by remember { mutableStateOf(currentUserId) }
    LaunchedEffect(currentUserId) {
        val signedOutFromAccount = previousUserId != null && currentUserId == null
        previousUserId = currentUserId
        viewModel.onAuthUserChanged(currentUserId)
        if (signedOutFromAccount && currentDestination?.hasRoute<Screen.Details>() == true) {
            val detailsRoute = navBackStackEntry?.toRoute<Screen.Details>()
            if (detailsRoute?.creatureId != WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID) {
                navController.popBackStack(Screen.MainTabs, inclusive = false)
            }
        }
    }

    val creaturesState by viewModel.creaturesState.collectAsStateWithLifecycle()
    val filteredCreatures by viewModel.filteredCreatures.collectAsStateWithLifecycle()
    val shortcutPrefs by viewModel.shortcutPrefs.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val visionCatalogState by viewModel.visionCatalogState.collectAsStateWithLifecycle()
    val debugModeEnabled by viewModel.debugModeEnabled.collectAsStateWithLifecycle()
    val scanTraceLogs by viewModel.scanTraceLogs.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val pendingDiscovery by viewModel.pendingDiscovery.collectAsStateWithLifecycle()
    val isCreatureActionInProgress by viewModel.isCreatureActionInProgress.collectAsStateWithLifecycle()
    val authPromptRequest by viewModel.authPromptRequest.collectAsStateWithLifecycle()
    val isSignInInProgress by viewModel.isSignInInProgress.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSettingsSheet by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val triggerGoogleSignIn = {
        viewModel.onSignInFlowStarted()
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { viewModel.onSignInFlowSucceeded() },
            onAuthError = { msg -> viewModel.onSignInFlowFailed(msg) },
            scope = coroutineScope,
            onAuthCancelled = { viewModel.onSignInFlowCancelled() }
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.isUndoRelease) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && event.isUndoRelease) {
                viewModel.undoRelease()
            }
        }
    }

    authPromptRequest?.let { prompt ->
        ContextualAuthPromptDialog(
            request = prompt,
            onConfirmSignIn = triggerGoogleSignIn,
            onDismiss = viewModel::dismissAuthPrompt
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            trainerEmail = trainerEmail,
            currentPrefs = shortcutPrefs,
            visionCatalogState = visionCatalogState,
            debugModeEnabled = debugModeEnabled,
            scanTraceLogs = scanTraceLogs,
            onUpdateShortcutPrefs = { keys, showTips, autoSave ->
                viewModel.updateShortcutPreferences(keys, showTips, autoSave)
            },
            onDownloadVisionPack = viewModel::startVisionPackDownload,
            onCancelVisionDownload = viewModel::cancelVisionPackDownload,
            onSelectActiveModel = viewModel::selectActiveVisionModel,
            onDeleteVisionPack = viewModel::removeVisionPack,
            onRunDeviceBenchmark = { viewModel.runDeviceBenchmark(context) },
            onClearLegacyGemmaStorage = viewModel::clearLegacyGemmaStorage,
            onToggleDebugMode = { enabled -> viewModel.setDebugModeEnabled(context, enabled) },
            onClearScanTraceLogs = viewModel::clearScanTraceLogs,
            onScanLogsCopied = viewModel::notifyLogsCopied,
            onSignOutConfirmed = onSignOut,
            onDismiss = { showSettingsSheet = false },
            isSignedIn = currentUserId != null,
            isSignInInProgress = isSignInInProgress,
            onSignInRequested = triggerGoogleSignIn
        )
    }

    val isDetailsScreen = currentDestination?.hasRoute<Screen.Details>() == true
    val caughtCount = (creaturesState as? UiState.Success)?.data?.size ?: 0
    val primaryPagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })

    fun navigateTopTab(route: Screen) {
        val targetPage = when (route) {
            Screen.Scanner -> 0
            Screen.WildDex -> 1
            Screen.Guide -> 2
            else -> return
        }
        if (currentDestination?.hasRoute<Screen.MainTabs>() != true) {
            navController.popBackStack(Screen.MainTabs, inclusive = false)
        }
        coroutineScope.launch {
            primaryPagerState.animateScrollToPage(targetPage)
        }
    }

    val activeTabIndex = primaryPagerState.targetPage
    val scannerSelected = !isDetailsScreen && activeTabIndex == 0
    val wildDexSelected = !isDetailsScreen && activeTabIndex == 1
    val guideSelected = !isDetailsScreen && activeTabIndex == 2

    BackHandler(enabled = !isDetailsScreen && primaryPagerState.currentPage != 0) {
        coroutineScope.launch {
            primaryPagerState.animateScrollToPage(0)
        }
    }

    @Suppress("UnusedBoxWithConstraintsScope")
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail && !isDetailsScreen) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = scannerSelected,
                        onClick = { navigateTopTab(Screen.Scanner) },
                        icon = {
                            Icon(
                                imageVector = if (scannerSelected) Icons.Filled.CameraAlt else Icons.Outlined.CameraAlt,
                                contentDescription = "Scanner"
                            )
                        },
                        label = { Text("Scanner") },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = WildDexCrimson,
                            selectedTextColor = WildDexCrimson,
                            indicatorColor = WildDexCrimsonSoft
                        ),
                        modifier = Modifier.testTag("nav_scanner")
                    )
                    NavigationRailItem(
                        selected = wildDexSelected,
                        onClick = { navigateTopTab(Screen.WildDex) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (caughtCount > 0) {
                                        Badge(containerColor = WildDexCrimson, contentColor = Color.White) {
                                            Text("$caughtCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (wildDexSelected) Icons.Filled.CatchingPokemon else Icons.Outlined.CatchingPokemon,
                                    contentDescription = AppConfig.MY_COLLECTION_NAME
                                )
                            }
                        },
                        label = { Text(AppConfig.APP_NAME) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = WildDexCrimson,
                            selectedTextColor = WildDexCrimson,
                            indicatorColor = WildDexCrimsonSoft
                        ),
                        modifier = Modifier.testTag("nav_wilddex")
                    )
                    NavigationRailItem(
                        selected = guideSelected,
                        onClick = { navigateTopTab(Screen.Guide) },
                        icon = {
                            Icon(
                                imageVector = if (guideSelected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                                contentDescription = "Field Guide"
                            )
                        },
                        label = { Text("Guide") },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = WildDexCrimson,
                            selectedTextColor = WildDexCrimson,
                            indicatorColor = WildDexCrimsonSoft
                        ),
                        modifier = Modifier.testTag("nav_guide")
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState)
                },
                bottomBar = {
                    if (!isDetailsScreen && !useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            NavigationBarItem(
                                selected = scannerSelected,
                                onClick = { navigateTopTab(Screen.Scanner) },
                                icon = {
                                    Icon(
                                        imageVector = if (scannerSelected) Icons.Filled.CameraAlt else Icons.Outlined.CameraAlt,
                                        contentDescription = "Scanner"
                                    )
                                },
                                label = { Text("Scanner") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = WildDexCrimson,
                                    selectedTextColor = WildDexCrimson,
                                    indicatorColor = WildDexCrimsonSoft
                                ),
                                modifier = Modifier.testTag("nav_scanner")
                            )

                            NavigationBarItem(
                                selected = wildDexSelected,
                                onClick = { navigateTopTab(Screen.WildDex) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (caughtCount > 0) {
                                                Badge(containerColor = WildDexCrimson, contentColor = Color.White) {
                                                    Text("$caughtCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (wildDexSelected) Icons.Filled.CatchingPokemon else Icons.Outlined.CatchingPokemon,
                                            contentDescription = AppConfig.MY_COLLECTION_NAME
                                        )
                                    }
                                },
                                label = { Text(AppConfig.APP_NAME) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = WildDexCrimson,
                                    selectedTextColor = WildDexCrimson,
                                    indicatorColor = WildDexCrimsonSoft
                                ),
                                modifier = Modifier.testTag("nav_wilddex")
                            )

                            NavigationBarItem(
                                selected = guideSelected,
                                onClick = { navigateTopTab(Screen.Guide) },
                                icon = {
                                    Icon(
                                        imageVector = if (guideSelected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                                        contentDescription = "Field Guide"
                                    )
                                },
                                label = { Text("Guide") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = WildDexCrimson,
                                    selectedTextColor = WildDexCrimson,
                                    indicatorColor = WildDexCrimsonSoft
                                ),
                                modifier = Modifier.testTag("nav_guide")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Screen.MainTabs,
                    modifier = Modifier.padding(innerPadding)
                ) {
            composable<Screen.MainTabs> {
                PrimaryTabsPager(
                    pagerState = primaryPagerState,
                    scannerContent = {
                        ScannerScreen(
                            scannerState = scannerState,
                            visionCatalogState = visionCatalogState,
                            creaturesState = creaturesState,
                            shortcutPrefs = shortcutPrefs,
                            caughtCount = caughtCount,
                            onPickPhotoResult = { uri ->
                                viewModel.scanPhoto(context, uri) { id ->
                                    navController.navigate(Screen.Details(id))
                                }
                            },
                            onRetryLastPhoto = { uri ->
                                viewModel.scanPhoto(context, uri) { id ->
                                    navController.navigate(Screen.Details(id))
                                }
                            },
                            onConsentOnlineScan = { uri ->
                                viewModel.runConsentedOnlineScan(context, uri) { id ->
                                    navController.navigate(Screen.Details(id))
                                }
                            },
                            onCancelScan = { viewModel.cancelScan() },
                            onDismissError = { viewModel.resetScannerToIdle() },
                            onTrySample = { sample ->
                                viewModel.trySampleCreature(sample) { id ->
                                    navController.navigate(Screen.Details(id))
                                }
                            },
                            onCreatureClick = { id ->
                                navController.navigate(Screen.Details(id))
                            },
                            onToggleScannerTips = { show ->
                                viewModel.updateShortcutPreferences(
                                    pinnedKeys = shortcutPrefs.pinnedShortcuts,
                                    showScannerTips = show,
                                    autoSaveScans = shortcutPrefs.autoSaveScans
                                )
                            },
                            onOpenOfflineEngineSettings = { showSettingsSheet = true },
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    },
                    wildDexContent = {
                        WildDexScreen(
                            creaturesState = creaturesState,
                            filteredCreatures = filteredCreatures,
                            searchQuery = searchQuery,
                            selectedFilter = selectedFilter,
                            sortMode = sortMode,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::updateFilter,
                            onSortChange = viewModel::updateSort,
                            onClearFilters = viewModel::clearFilters,
                            onRetryLoad = viewModel::retryObserveCreatures,
                            onCreatureClick = { id ->
                                navController.navigate(Screen.Details(id))
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onGoToScanner = { navigateTopTab(Screen.Scanner) },
                            onTrySample = {
                                viewModel.trySampleCreature(null) { id ->
                                    navController.navigate(Screen.Details(id))
                                }
                            },
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    },
                    guideContent = {
                        GuideScreen(
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    }
                )
            }

            composable<Screen.Details> { backStackEntry ->
                val detailsRoute = backStackEntry.toRoute<Screen.Details>()

                DetailsPagerScreen(
                    initialCreatureId = detailsRoute.creatureId,
                    creaturesState = creaturesState,
                    filteredCreatures = filteredCreatures,
                    onResolveSpecies = { id ->
                        if (id == WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID) {
                            pendingDiscovery
                        } else {
                            (creaturesState as? UiState.Success)?.data?.firstOrNull { it.id == id }
                                ?: viewModel.findCreatureForDetails(id)
                        }
                    },
                    onBack = { navController.navigateUp() },
                    onGoToScanner = { navigateTopTab(Screen.Scanner) },
                    onCatchCreature = { entry ->
                        viewModel.catchCreature(entry) { savedId ->
                            navController.navigate(Screen.Details(savedId)) {
                                popUpTo(Screen.Details(detailsRoute.creatureId)) { inclusive = true }
                            }
                        }
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRenameCreature = viewModel::renameCreature,
                    onReleaseCreature = { entry ->
                        viewModel.releaseCreature(entry) {
                            navController.navigateUp()
                        }
                    },
                    onOpenSettings = { showSettingsSheet = true },
                    isActionInProgress = isCreatureActionInProgress,
                    onEnsureCreatureLoaded = viewModel::ensureCreatureForDetails
                )
            }
        }
            }
        }
    }
}
