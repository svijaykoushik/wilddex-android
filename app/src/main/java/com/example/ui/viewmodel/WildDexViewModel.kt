package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import com.example.AppConfig
import com.example.R
import com.example.data.StarterSpecies
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.ScanTraceEntry
import com.example.data.ai.ScanTraceStore
import com.example.data.ai.VisionBenchmarkState
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionImagePreprocessor
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.ai.VisionPreprocessingPreview
import com.example.data.ai.WildlifeAiService
import com.example.data.ai.WildlifeScanResult
import com.example.data.local.LocalSightingEntity
import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.data.repository.WildDexRepository
import com.example.data.sync.SyncStatus
import com.example.util.CapturedPhotoStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data class ReadingPhoto(val photoUri: String) : ScannerUiState
    data class Identifying(
        val photoUri: String,
        val previewBitmap: Bitmap?,
        val stageLabel: String = "Identifying animal...",
        val preprocessingPreview: VisionPreprocessingPreview? = null
    ) : ScannerUiState
    data class MatchFound(
        val creatureName: String,
        val aiSource: AiEngineSource? = null
    ) : ScannerUiState
    data object Cancelled : ScannerUiState
    data class Error(
        val title: String,
        val message: String,
        val lastPhotoUri: String? = null,
        val lowConfidenceScore: Float? = null,
        val lowConfidenceModel: OfflineVisionModel? = null,
        val canRequestOnlineFallback: Boolean = false
    ) : ScannerUiState
}

enum class CollectionFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    COMMON("Common"),
    UNCOMMON("Uncommon"),
    RARE("Rare"),
    LEGENDARY("Legendary")
}

enum class CollectionSort(val label: String) {
    NEWEST("Newest"),
    NAME("A–Z"),
    RARITY("Rarity")
}

data class SnackbarNotification(
    val message: String,
    val actionLabel: String? = null,
    val isUndoRelease: Boolean = false
)

sealed interface AuthPromptRequest {
    data class FirstSightingBackup(val creatureName: String) : AuthPromptRequest
    data class VisionPackDownload(val packId: VisionPackId) : AuthPromptRequest
}

private data class ReleasedSnapshotRecord(
    val ownerUid: String?,
    val snapshot: LocalSightingEntity
)

private data class CachedSavedCreature(
    val ownerUid: String?,
    val entry: SpeciesEntry
)

class WildDexViewModel(
    private val repository: WildDexRepository,
    private val aiService: WildlifeAiService,
    private val visionPackManager: OfflineVisionPackManager,
    initialUserId: String? = null
) : ViewModel() {

    val visionCatalogState: StateFlow<VisionCatalogState> = visionPackManager.catalogState
    val debugModeEnabled: StateFlow<Boolean> = ScanTraceStore.debugModeEnabled
    val scanTraceLogs: StateFlow<List<ScanTraceEntry>> = ScanTraceStore.entries

    private val _activeUserId = MutableStateFlow(initialUserId?.takeIf { it.isNotBlank() })
    val activeUserId: StateFlow<String?> = _activeUserId.asStateFlow()

    private val _authPromptRequest = MutableStateFlow<AuthPromptRequest?>(null)
    val authPromptRequest: StateFlow<AuthPromptRequest?> = _authPromptRequest.asStateFlow()

    private val _isSignInInProgress = MutableStateFlow(false)
    val isSignInInProgress: StateFlow<Boolean> = _isSignInInProgress.asStateFlow()

    private var pendingDownloadAfterAuth: VisionPackId? = null

    val syncStatus: StateFlow<SyncStatus> = repository.syncStatusFlow

    private val creaturesRetryTrigger = MutableStateFlow(0)
    private val _recentlySavedCreatures = MutableStateFlow<Map<String, CachedSavedCreature>>(emptyMap())
    private var authSessionPrefsJob: Job? = null

    init {
        val startingUid = _activeUserId.value
        if (startingUid != null) {
            repository.setActiveAccount(startingUid)
            authSessionPrefsJob = viewModelScope.launch {
                repository.recordSignedInSession(startingUid)
            }
        }
    }

    fun onAuthUserChanged(userId: String?) {
        val normalized = userId?.takeIf { it.isNotBlank() }
        if (normalized == _activeUserId.value) return
        lastReleasedRecord = null
        _recentlySavedCreatures.value = emptyMap()
        _activeUserId.value = normalized
        repository.setActiveAccount(normalized)
        if (normalized != null) {
            _authPromptRequest.value = null
            _isSignInInProgress.value = false
            val packToDownload = pendingDownloadAfterAuth
            pendingDownloadAfterAuth = null
            if (packToDownload != null) {
                visionPackManager.startDownload(packToDownload, isAuthenticated = true)
            }
        } else {
            pendingDownloadAfterAuth = null
        }
        authSessionPrefsJob?.cancel()
        authSessionPrefsJob = viewModelScope.launch {
            if (normalized == null) {
                repository.clearSignedOutSessionState()
            } else {
                repository.recordSignedInSession(normalized)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val creaturesState: StateFlow<UiState<List<SpeciesEntry>>> = combine(
        _activeUserId,
        creaturesRetryTrigger
    ) { uid, _ -> uid }
        .flatMapLatest { uid ->
            combine(
                repository.observeCreatures(uid),
                _recentlySavedCreatures
            ) { list, recentMap ->
                val existingIds = list.asSequence().map { it.id }.toHashSet()
                val pendingLocal = recentMap.values
                    .asSequence()
                    .filter { it.ownerUid == uid && it.entry.id !in existingIds }
                    .map { it.entry }
                    .toList()
                val merged = if (pendingLocal.isEmpty()) list else list + pendingLocal
                val sorted = merged.sortedByDescending { it.capturedAt ?: it.createdAt ?: Timestamp(0, 0) }
                UiState.Success(sorted) as UiState<List<SpeciesEntry>>
            }
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing WildDex creatures", error)
                    emit(
                        UiState.Error(
                            "We couldn't load your ${AppConfig.APP_NAME} right now. Tap Retry to try again."
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun retryObserveCreatures() {
        creaturesRetryTrigger.value += 1
        repository.requestSync(_activeUserId.value)
    }

    val shortcutPrefs: StateFlow<ShortcutPreferences> = repository
        .observeShortcutPreferences()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing shortcut preferences", error)
            emit(ShortcutPreferences(id = "shortcuts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ShortcutPreferences(id = "shortcuts")
        )

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _pendingDiscovery = MutableStateFlow<SpeciesEntry?>(null)
    val pendingDiscovery: StateFlow<SpeciesEntry?> = _pendingDiscovery.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(CollectionFilter.ALL)
    val selectedFilter: StateFlow<CollectionFilter> = _selectedFilter.asStateFlow()

    private val _sortMode = MutableStateFlow(CollectionSort.NEWEST)
    val sortMode: StateFlow<CollectionSort> = _sortMode.asStateFlow()

    private val _isCreatureActionInProgress = MutableStateFlow(false)
    val isCreatureActionInProgress: StateFlow<Boolean> = _isCreatureActionInProgress.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarNotification>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarNotification> = _snackbarEvents.asSharedFlow()

    private var lastReleasedRecord: ReleasedSnapshotRecord? = null
    private var activeScanJob: Job? = null
    private val scanCounter = AtomicInteger(0)

    val filteredCreatures: StateFlow<List<SpeciesEntry>> = combine(
        creaturesState,
        _searchQuery,
        _selectedFilter,
        _sortMode
    ) { state, query, filter, sort ->
        val list = (state as? UiState.Success)?.data ?: emptyList()
        val trimmedQuery = query.trim().lowercase()
        val filtered = list.filter { entry ->
            val matchesQuery = trimmedQuery.isEmpty() ||
                entry.commonName.lowercase().contains(trimmedQuery) ||
                entry.scientificName.lowercase().contains(trimmedQuery) ||
                entry.habitat.lowercase().contains(trimmedQuery)
            val matchesFilter = when (filter) {
                CollectionFilter.ALL -> true
                CollectionFilter.FAVORITES -> entry.favorite
                CollectionFilter.COMMON -> entry.rarityTier == Rarity.COMMON
                CollectionFilter.UNCOMMON -> entry.rarityTier == Rarity.UNCOMMON
                CollectionFilter.RARE -> entry.rarityTier == Rarity.RARE
                CollectionFilter.LEGENDARY -> entry.rarityTier == Rarity.LEGENDARY
            }
            matchesQuery && matchesFilter
        }
        when (sort) {
            CollectionSort.NEWEST -> filtered.sortedByDescending { it.capturedAt ?: it.createdAt ?: Timestamp(0, 0) }
            CollectionSort.NAME -> filtered.sortedBy { it.commonName.lowercase() }
            CollectionSort.RARITY -> filtered.sortedByDescending { it.rarityTier.ordinal }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun scanPhoto(context: Context, uri: Uri, onOpenDetails: (String) -> Unit) {
        launchPhotoScan(
            context = context,
            uri = uri,
            useOnlineFallback = false,
            onOpenDetails = onOpenDetails
        )
    }

    fun runConsentedOnlineScan(context: Context, uri: Uri, onOpenDetails: (String) -> Unit) {
        launchPhotoScan(
            context = context,
            uri = uri,
            useOnlineFallback = true,
            onOpenDetails = onOpenDetails
        )
    }

    private fun launchPhotoScan(
        context: Context,
        uri: Uri,
        useOnlineFallback: Boolean,
        onOpenDetails: (String) -> Unit
    ) {
        val uriString = uri.toString()
        val traceId = "scan#${scanCounter.incrementAndGet()}"
        val scanStartMs = SystemClock.elapsedRealtime()
        if (activeScanJob?.isActive == true) {
            ScanTraceStore.i(TAG, "Cancelling previous in-flight scan before starting new scan", traceId)
        }
        activeScanJob?.cancel()
        ScanTraceStore.i(
            TAG,
            "Scan started (mode=${if (useOnlineFallback) "consented_online" else "offline_first"}): " +
                "uri=$uriString, equippedModel=${visionCatalogState.value.activeModel.shortBadgeLabel}, " +
                "installedPacks=${visionCatalogState.value.installedCount}, " +
                "autoSave=${shortcutPrefs.value.autoSaveScans}",
            traceId
        )
        activeScanJob = viewModelScope.launch {
            try {
                _scannerState.value = ScannerUiState.ReadingPhoto(uriString)
                ScanTraceStore.d(TAG, "UI state -> ReadingPhoto", traceId)
                val appContext = context.applicationContext
                val bitmap = aiService.decodeScaledBitmap(
                    context = appContext,
                    uri = uri,
                    traceId = traceId
                )
                if (bitmap == null) {
                    val elapsedMs = SystemClock.elapsedRealtime() - scanStartMs
                    ScanTraceStore.w(TAG, "UI state -> Error (Couldn't Open Photo) after ${elapsedMs}ms", traceId)
                    _scannerState.value = ScannerUiState.Error(
                        title = "Couldn't Open Photo",
                        message = "That image file couldn't be read. Please choose a different photo from your gallery.",
                        lastPhotoUri = uriString
                    )
                    return@launch
                }

                val localPhotoUri = CapturedPhotoStore.persistLocalPhotoOnly(appContext, bitmap)
                val persistentUri = localPhotoUri ?: uriString
                ScanTraceStore.d(
                    TAG,
                    "Persisted capped local photo (localUri=${localPhotoUri != null})",
                    traceId
                )

                val activeModel = visionCatalogState.value.activeModel
                val preprocessingPreview = withContext(Dispatchers.Default) {
                    VisionImagePreprocessor.createPreview(
                        source = bitmap,
                        activeModel = activeModel,
                        isOnlineExpert = useOnlineFallback
                    )
                }
                val initialStage = if (useOnlineFallback) {
                    "Checking with Online Expert..."
                } else {
                    "Preparing ${activeModel.displayName} scan..."
                }
                ScanTraceStore.d(TAG, "UI state -> Identifying (stage='$initialStage')", traceId)
                val previewStartMs = SystemClock.elapsedRealtime()
                _scannerState.value = ScannerUiState.Identifying(
                    photoUri = uriString,
                    previewBitmap = bitmap,
                    stageLabel = initialStage,
                    preprocessingPreview = preprocessingPreview
                )

                val stageCallback: (String) -> Unit = { stage ->
                    ScanTraceStore.d(TAG, "Stage changed -> '$stage'", traceId)
                    val current = _scannerState.value
                    if (current is ScannerUiState.Identifying && current.photoUri == uriString) {
                        _scannerState.value = current.copy(stageLabel = stage)
                    }
                }

                val result = if (useOnlineFallback) {
                    aiService.identifyWithOnlineFallback(
                        bitmap = bitmap,
                        photoUri = persistentUri,
                        traceId = traceId,
                        onStageChanged = stageCallback
                    )
                } else {
                    aiService.identifyAnimal(
                        bitmap = bitmap,
                        photoUri = persistentUri,
                        traceId = traceId,
                        onStageChanged = stageCallback
                    )
                }

                if (!useOnlineFallback) {
                    val previewElapsedMs = SystemClock.elapsedRealtime() - previewStartMs
                    val remainingMs = PREPROCESSING_PREVIEW_MIN_MS - previewElapsedMs
                    if (remainingMs > 0L) {
                        delay(remainingMs)
                    }
                }

                val elapsedMs = SystemClock.elapsedRealtime() - scanStartMs
                when (result) {
                    is WildlifeScanResult.Identified -> {
                        val discovered = result.entry.copy(
                            photoUri = persistentUri,
                            photoData = null
                        )
                        ScanTraceStore.i(
                            TAG,
                            "Scan identified '${discovered.commonName}' (${discovered.speciesKey}) " +
                                "via ${discovered.aiSource ?: "UNKNOWN"} in ${elapsedMs}ms",
                            traceId
                        )
                        if (shortcutPrefs.value.showScannerTips) {
                            viewModelScope.launch {
                                repository.markScannerTipsDismissed(_activeUserId.value)
                            }
                        }
                        if (shortcutPrefs.value.autoSaveScans) {
                            ScanTraceStore.d(TAG, "Auto-save enabled; saving creature locally", traceId)
                            val activeUid = _activeUserId.value
                            val saveResult = repository.saveCreatureEntry(activeUid, discovered)
                            saveResult.fold(
                                onSuccess = { savedEntry ->
                                    cacheSavedCreatureAndAwaitVisible(activeUid, savedEntry)
                                    ScanTraceStore.i(TAG, "Auto-saved creature id=${savedEntry.id}; navigating to Details", traceId)
                                    _scannerState.value = ScannerUiState.MatchFound(
                                        creatureName = discovered.commonName,
                                        aiSource = discovered.engineSource
                                    )
                                    _snackbarEvents.tryEmit(
                                        SnackbarNotification("Caught ${discovered.commonName} to your ${AppConfig.APP_NAME}!")
                                    )
                                    maybeOfferPostFirstSightingSignIn(discovered.commonName)
                                    onOpenDetails(savedEntry.id)
                                },
                                onFailure = { err ->
                                    ScanTraceStore.w(
                                        TAG,
                                        "Auto-save failed; falling back to pending discovery",
                                        traceId,
                                        err
                                    )
                                    _pendingDiscovery.value = discovered
                                    _scannerState.value = ScannerUiState.MatchFound(
                                        creatureName = discovered.commonName,
                                        aiSource = discovered.engineSource
                                    )
                                    onOpenDetails(PENDING_DISCOVERY_ROUTE_ID)
                                }
                            )
                        } else {
                            ScanTraceStore.d(TAG, "Storing discovery as pending and navigating to Details", traceId)
                            _pendingDiscovery.value = discovered
                            _scannerState.value = ScannerUiState.MatchFound(
                                creatureName = discovered.commonName,
                                aiSource = discovered.engineSource
                            )
                            onOpenDetails(PENDING_DISCOVERY_ROUTE_ID)
                        }
                    }
                    is WildlifeScanResult.LowConfidenceOffline -> {
                        ScanTraceStore.w(
                            TAG,
                            "UI state -> LowConfidenceOffline (score=${result.bestConfidenceScore}) after ${elapsedMs}ms",
                            traceId
                        )
                        _scannerState.value = ScannerUiState.Error(
                            title = result.title,
                            message = result.message,
                            lastPhotoUri = uriString,
                            lowConfidenceScore = result.bestConfidenceScore,
                            lowConfidenceModel = result.visionModel,
                            canRequestOnlineFallback = true
                        )
                    }
                    is WildlifeScanResult.Error -> {
                        ScanTraceStore.w(
                            TAG,
                            "UI state -> Error (title='${result.title}') after ${elapsedMs}ms: ${result.message}",
                            traceId
                        )
                        _scannerState.value = ScannerUiState.Error(
                            title = result.title,
                            message = result.message,
                            lastPhotoUri = uriString,
                            lowConfidenceScore = null,
                            canRequestOnlineFallback = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                val elapsedMs = SystemClock.elapsedRealtime() - scanStartMs
                ScanTraceStore.i(TAG, "Scan coroutine cancelled after ${elapsedMs}ms", traceId)
                throw e
            }
        }
    }

    fun cancelScan() {
        val currentState = _scannerState.value::class.simpleName
        ScanTraceStore.i(TAG, "User cancelled active scan (previousState=$currentState, activeJob=${activeScanJob?.isActive})")
        activeScanJob?.cancel()
        activeScanJob = null
        _scannerState.value = ScannerUiState.Cancelled
        _snackbarEvents.tryEmit(SnackbarNotification("Scan cancelled safely."))
    }

    fun resetScannerToIdle() {
        ScanTraceStore.d(TAG, "Resetting scanner UI state to Idle")
        _scannerState.value = ScannerUiState.Idle
    }

    fun setDebugModeEnabled(context: Context, enabled: Boolean) {
        ScanTraceStore.setDebugModeEnabled(context, enabled)
        _snackbarEvents.tryEmit(
            SnackbarNotification(
                if (enabled) "Debug mode enabled — scan trace viewer is now visible."
                else "Debug mode disabled."
            )
        )
    }

    fun clearScanTraceLogs() {
        ScanTraceStore.clear()
        _snackbarEvents.tryEmit(SnackbarNotification("Cleared scan trace logs."))
    }

    fun notifyLogsCopied() {
        _snackbarEvents.tryEmit(SnackbarNotification("Copied scan trace logs to clipboard."))
    }

    fun startVisionPackDownload(packId: VisionPackId) {
        val isSignedIn = _activeUserId.value != null
        if (!isSignedIn) {
            val packState = visionCatalogState.value.packs[packId]
            if (packState !is VisionPackState.Ready) {
                pendingDownloadAfterAuth = packId
                _authPromptRequest.value = AuthPromptRequest.VisionPackDownload(packId)
                return
            }
        }
        visionPackManager.startDownload(packId, isAuthenticated = isSignedIn)
    }

    fun dismissAuthPrompt() {
        _authPromptRequest.value = null
        pendingDownloadAfterAuth = null
    }

    fun onSignInFlowStarted() {
        _authPromptRequest.value = null
        _isSignInInProgress.value = true
    }

    fun onSignInFlowCancelled() {
        _isSignInInProgress.value = false
        pendingDownloadAfterAuth = null
        _snackbarEvents.tryEmit(
            SnackbarNotification("Sign-in cancelled. Your local ${AppConfig.APP_NAME} remains ready offline.")
        )
    }

    fun onSignInFlowFailed(message: String) {
        _isSignInInProgress.value = false
        pendingDownloadAfterAuth = null
        _snackbarEvents.tryEmit(SnackbarNotification(message))
    }

    fun onSignInFlowSucceeded() {
        _isSignInInProgress.value = false
    }

    fun cancelVisionPackDownload(packId: VisionPackId) {
        visionPackManager.cancelDownload(packId)
        _snackbarEvents.tryEmit(SnackbarNotification("Cancelled ${packId.shortBadgeLabel} download."))
    }

    fun selectActiveVisionModel(model: OfflineVisionModel) {
        if (visionPackManager.setActiveModel(model)) {
            viewModelScope.launch {
                aiService.releaseVisionClassifier()
            }
            _snackbarEvents.tryEmit(
                SnackbarNotification("Equipped ${model.shortBadgeLabel} for offline scans!")
            )
        }
    }

    fun selectActiveVisionPack(packId: VisionPackId) {
        selectActiveVisionModel(OfflineVisionModel.fromPackId(packId))
    }

    fun removeVisionPack(packId: VisionPackId) {
        val wasActive = visionCatalogState.value.activeModel.packId == packId
        visionPackManager.deletePack(packId) { deletedPath ->
            aiService.releaseVisionClassifier(onlyIfPathMatches = deletedPath)
        }
        val msg = if (wasActive) {
            "Removed ${packId.shortBadgeLabel} from your Bag. Switched back to Observer."
        } else {
            "Removed ${packId.shortBadgeLabel} from your Bag."
        }
        _snackbarEvents.tryEmit(SnackbarNotification(msg))
    }

    fun clearLegacyGemmaStorage() {
        visionPackManager.clearLegacyGemmaStorage { freedBytes ->
            val mb = freedBytes / 1_000_000.0
            val label = if (freedBytes > 0L) {
                "Freed extra scanner space (${String.format(Locale.US, "%.0f MB", mb)} recovered)."
            } else {
                "Scanner storage is already clean."
            }
            _snackbarEvents.tryEmit(SnackbarNotification(label))
        }
    }

    fun runDeviceBenchmark(context: Context) {
        val currentBench = visionCatalogState.value.benchmarkState
        if (currentBench is VisionBenchmarkState.Running) return

        val appContext = context.applicationContext
        val engineLabel = visionCatalogState.value.activeModel.shortBadgeLabel
        visionPackManager.setBenchmarkState(VisionBenchmarkState.Running(engineLabel))

        viewModelScope.launch {
            var sampleBitmap: Bitmap? = null
            try {
                sampleBitmap = withContext(Dispatchers.IO) {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = BitmapFactory.decodeResource(appContext.resources, R.drawable.img_red_fox, opts)
                        ?: return@withContext null
                    com.example.data.ai.VisionImagePreprocessor.scaleProportionallyToMaxSide(
                        source = decoded,
                        maxSidePx = com.example.data.ai.VisionImagePreprocessor.SCAN_MAX_SIDE_PX,
                        recycleSourceIfReplaced = true
                    )
                }
                if (sampleBitmap == null) {
                    visionPackManager.setBenchmarkState(
                        VisionBenchmarkState.Failed("Couldn't load the bundled Red Fox sample for the speed check.")
                    )
                    return@launch
                }
                val result = aiService.runVisionBenchmark(sampleBitmap)
                visionPackManager.setBenchmarkState(result)
            } catch (e: CancellationException) {
                visionPackManager.setBenchmarkState(VisionBenchmarkState.Idle)
                throw e
            } catch (t: Throwable) {
                visionPackManager.setBenchmarkState(
                    VisionBenchmarkState.Failed("Couldn't complete the phone speed check. Please try again.")
                )
            } finally {
                sampleBitmap?.recycle()
            }
        }
    }

    fun trySampleCreature(sample: SpeciesEntry? = null, onOpenDetails: (String) -> Unit) {
        val chosen = sample ?: StarterSpecies.samples.random()
        Log.i(TAG, "Opening sample creature '${chosen.commonName}' (${chosen.speciesKey})")
        _pendingDiscovery.value = chosen
        _scannerState.value = ScannerUiState.MatchFound(chosen.commonName, chosen.engineSource)
        onOpenDetails(PENDING_DISCOVERY_ROUTE_ID)
    }

    fun findCreatureForDetails(creatureId: String): SpeciesEntry? {
        if (creatureId == PENDING_DISCOVERY_ROUTE_ID) {
            return _pendingDiscovery.value
        }
        val list = (creaturesState.value as? UiState.Success)?.data
        val fromList = list?.firstOrNull { it.id == creatureId }
        if (fromList != null) return fromList
        val cached = _recentlySavedCreatures.value[creatureId]
        return if (cached != null && cached.ownerUid == _activeUserId.value) {
            cached.entry
        } else {
            null
        }
    }

    suspend fun ensureCreatureForDetails(creatureId: String): SpeciesEntry? {
        findCreatureForDetails(creatureId)?.let { return it }
        if (creatureId.isBlank() || creatureId == PENDING_DISCOVERY_ROUTE_ID) return null
        val activeUid = _activeUserId.value
        val fetched = repository.getCreatureById(activeUid, creatureId) ?: return null
        cacheSavedCreature(activeUid, fetched)
        return fetched
    }

    private fun cacheSavedCreature(activeUid: String?, savedEntry: SpeciesEntry) {
        if (savedEntry.id.isBlank()) return
        _recentlySavedCreatures.update { current ->
            val trimmed = if (current.size >= 16) {
                current.entries.drop(current.size - 15).associate { it.key to it.value }
            } else {
                current
            }
            trimmed + (savedEntry.id to CachedSavedCreature(ownerUid = activeUid, entry = savedEntry))
        }
    }

    private suspend fun cacheSavedCreatureAndAwaitVisible(activeUid: String?, savedEntry: SpeciesEntry) {
        cacheSavedCreature(activeUid, savedEntry)
        withTimeoutOrNull(250L) {
            creaturesState.first { state ->
                state is UiState.Success && state.data.any { it.id == savedEntry.id }
            }
        }
    }

    fun catchCreature(entry: SpeciesEntry, onCaughtId: (String) -> Unit) {
        if (_isCreatureActionInProgress.value) return
        viewModelScope.launch {
            _isCreatureActionInProgress.value = true
            try {
                val activeUid = _activeUserId.value
                val result = repository.saveCreatureEntry(activeUid, entry)
                result.fold(
                    onSuccess = { savedEntry ->
                        cacheSavedCreatureAndAwaitVisible(activeUid, savedEntry)
                        _snackbarEvents.tryEmit(
                            SnackbarNotification("${entry.commonName} caught and saved to your ${AppConfig.APP_NAME}!")
                        )
                        maybeOfferPostFirstSightingSignIn(entry.commonName)
                        onCaughtId(savedEntry.id)
                        if (_pendingDiscovery.value?.speciesKey == entry.speciesKey) {
                            _pendingDiscovery.value = null
                        }
                    },
                    onFailure = {
                        _snackbarEvents.tryEmit(
                            SnackbarNotification("Couldn't save ${entry.commonName}. Please try again.")
                        )
                    }
                )
            } finally {
                _isCreatureActionInProgress.value = false
            }
        }
    }

    private suspend fun maybeOfferPostFirstSightingSignIn(creatureName: String) {
        if (_activeUserId.value != null) return
        val onboarding = repository.onboardingStateFlow.first()
        if (!onboarding.hasShownPostFirstCatchPrompt && _authPromptRequest.value == null) {
            repository.markPostFirstCatchPromptShown()
            _authPromptRequest.value = AuthPromptRequest.FirstSightingBackup(creatureName)
        }
    }

    fun toggleFavorite(entry: SpeciesEntry) {
        if (entry.id.isBlank()) {
            _pendingDiscovery.value = entry.copy(favorite = !entry.favorite)
            return
        }
        viewModelScope.launch {
            val nextFavorite = !entry.favorite
            val result = repository.toggleFavorite(_activeUserId.value, entry.id, nextFavorite)
            result.fold(
                onSuccess = {
                    _recentlySavedCreatures.update { current ->
                        val existing = current[entry.id] ?: return@update current
                        current + (entry.id to existing.copy(entry = existing.entry.copy(favorite = nextFavorite)))
                    }
                    val label = if (nextFavorite) "Added ${entry.commonName} to Favorites" else "Removed ${entry.commonName} from Favorites"
                    _snackbarEvents.tryEmit(SnackbarNotification(label))
                },
                onFailure = {
                    _snackbarEvents.tryEmit(
                        SnackbarNotification("Couldn't update favorite status. Please try again.")
                    )
                }
            )
        }
    }

    fun renameCreature(entry: SpeciesEntry, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            _snackbarEvents.tryEmit(SnackbarNotification("Please enter a name before saving."))
            return
        }
        if (entry.id.isBlank()) {
            _pendingDiscovery.value = entry.copy(commonName = trimmed)
            _snackbarEvents.tryEmit(SnackbarNotification("Updated name to $trimmed"))
            return
        }
        viewModelScope.launch {
            val result = repository.renameCreature(_activeUserId.value, entry.id, trimmed, entry.favorite)
            result.fold(
                onSuccess = {
                    _recentlySavedCreatures.update { current ->
                        val existing = current[entry.id] ?: return@update current
                        current + (entry.id to existing.copy(entry = existing.entry.copy(commonName = trimmed)))
                    }
                    _snackbarEvents.tryEmit(SnackbarNotification("Renamed to $trimmed"))
                },
                onFailure = {
                    _snackbarEvents.tryEmit(
                        SnackbarNotification("Couldn't rename ${entry.commonName}. Please try again.")
                    )
                }
            )
        }
    }

    fun releaseCreature(entry: SpeciesEntry, onReleased: () -> Unit) {
        if (_isCreatureActionInProgress.value) return
        if (entry.id.isBlank()) {
            _pendingDiscovery.value = null
            _snackbarEvents.tryEmit(SnackbarNotification("Discarded unsaved discovery."))
            onReleased()
            return
        }
        viewModelScope.launch {
            _isCreatureActionInProgress.value = true
            try {
                val activeUid = _activeUserId.value
                val result = repository.releaseCreature(activeUid, entry.id)
                result.fold(
                    onSuccess = { releasedSnapshot ->
                        _recentlySavedCreatures.update { it - entry.id }
                        lastReleasedRecord = ReleasedSnapshotRecord(
                            ownerUid = activeUid,
                            snapshot = releasedSnapshot
                        )
                        _snackbarEvents.tryEmit(
                            SnackbarNotification(
                                message = "Released ${entry.commonName} from your ${AppConfig.APP_NAME}.",
                                actionLabel = "Undo",
                                isUndoRelease = true
                            )
                        )
                        onReleased()
                    },
                    onFailure = {
                        lastReleasedRecord = null
                        _snackbarEvents.tryEmit(
                            SnackbarNotification("Couldn't release ${entry.commonName}. Please try again.")
                        )
                    }
                )
            } finally {
                _isCreatureActionInProgress.value = false
            }
        }
    }

    fun undoRelease() {
        val record = lastReleasedRecord ?: return
        lastReleasedRecord = null
        val currentUid = _activeUserId.value
        if (record.ownerUid != currentUid) return
        viewModelScope.launch {
            val result = repository.restoreReleasedCreature(currentUid, record.snapshot)
            result.fold(
                onSuccess = { restored ->
                    cacheSavedCreature(currentUid, restored.toSpeciesEntry())
                    _snackbarEvents.tryEmit(
                        SnackbarNotification("Restored ${restored.commonName} to your ${AppConfig.APP_NAME}!")
                    )
                },
                onFailure = {
                    _snackbarEvents.tryEmit(
                        SnackbarNotification("Couldn't restore ${record.snapshot.commonName}. Please try again.")
                    )
                }
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateFilter(filter: CollectionFilter) {
        _selectedFilter.value = filter
    }

    fun updateSort(sort: CollectionSort) {
        _sortMode.value = sort
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _selectedFilter.value = CollectionFilter.ALL
        _sortMode.value = CollectionSort.NEWEST
    }

    fun updateShortcutPreferences(
        pinnedKeys: List<String>,
        showScannerTips: Boolean,
        autoSaveScans: Boolean,
        showConfirmationSnackbar: Boolean = false
    ) {
        viewModelScope.launch {
            val updated = shortcutPrefs.value.copy(
                pinnedShortcuts = pinnedKeys.take(6),
                showScannerTips = showScannerTips,
                autoSaveScans = autoSaveScans
            )
            val result = repository.saveShortcutPreferences(updated, _activeUserId.value)
            result.fold(
                onSuccess = {
                    if (showConfirmationSnackbar) {
                        _snackbarEvents.tryEmit(SnackbarNotification("Saved your ${AppConfig.APP_NAME} shortcuts!"))
                    }
                },
                onFailure = {
                    _snackbarEvents.tryEmit(
                        SnackbarNotification("Couldn't save shortcut preferences. Please try again.")
                    )
                }
            )
        }
    }

    override fun onCleared() {
        repository.close()
        aiService.close()
        super.onCleared()
    }

    companion object {
        private const val TAG = "WildDexViewModel"
        private const val PREPROCESSING_PREVIEW_MIN_MS = 1250L
        const val PENDING_DISCOVERY_ROUTE_ID = "__pending_discovery__"
    }
}
