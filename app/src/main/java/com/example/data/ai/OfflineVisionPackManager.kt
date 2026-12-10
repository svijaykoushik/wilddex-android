package com.example.data.ai

import android.content.Context
import android.os.StatFs
import com.example.AppConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class VisionPackId(
    val storageSlug: String,
    val displayName: String,
    val shortBadgeLabel: String,
    val tierTag: String,
    val quantizationLabel: String,
    val hardwareProfile: String,
    val trainerDescription: String,
    val fileName: String,
    val downloadUrl: String,
    val approxBytes: Long,
    val minValidBytes: Long,
    val requiredFreeBytes: Long,
    val inputSizePx: Int,
    val cropPaddingPx: Int = 32
) {
    // Fastest & smallest pack offered first for Redmi 9 Power (Snapdragon 662)
    SCOUT_LITE0(
        storageSlug = "scout_lite0",
        displayName = "Scout Vision Pack",
        shortBadgeLabel = "Scout Vision",
        tierTag = "Fastest",
        quantizationLabel = "Compact • ~5.4 MB",
        hardwareProfile = "Light memory • Instant response on any phone",
        trainerDescription = "Lightning-fast offline wildlife recognizer. Spots over 400 animal species in a single snap while keeping your phone cool.",
        fileName = "efficientnet_lite0_int8.tflite",
        downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/1/efficientnet_lite0.tflite",
        approxBytes = 5_400_000L,
        minValidBytes = 1_000_000L,
        requiredFreeBytes = 25_000_000L,
        inputSizePx = 224,
        cropPaddingPx = 32
    ),
    RANGER_LITE2(
        storageSlug = "ranger_lite2",
        displayName = "Ranger Vision Pack",
        shortBadgeLabel = "Ranger Vision",
        tierTag = "High Detail",
        quantizationLabel = "Detailed • ~7.2 MB",
        hardwareProfile = "Balanced memory • Extra detail for distant shots",
        trainerDescription = "Sharper offline recognizer for birds, frogs, beetles, and distant field shots while keeping scans cool and responsive.",
        fileName = "efficientnet_lite2_int8.tflite",
        downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite2/int8/1/efficientnet_lite2.tflite",
        approxBytes = 7_200_000L,
        minValidBytes = 1_500_000L,
        requiredFreeBytes = 35_000_000L,
        inputSizePx = 260,
        cropPaddingPx = 32
    );

    val cropFraction: Float
        get() = inputSizePx.toFloat() / (inputSizePx + cropPaddingPx.coerceAtLeast(0)).toFloat()

    companion object {
        val orderedCatalog: List<VisionPackId> = listOf(SCOUT_LITE0, RANGER_LITE2)

        fun fromStorageSlug(raw: String?): VisionPackId? =
            entries.firstOrNull {
                it.storageSlug.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            }
    }
}

enum class OfflineVisionModel(
    val storageSlug: String,
    val displayName: String,
    val shortBadgeLabel: String,
    val tierTag: String,
    val capabilitySummary: String,
    val trainerDescription: String,
    val isBuiltIn: Boolean,
    val packId: VisionPackId?
) {
    OBSERVER(
        storageSlug = "observer",
        displayName = "Observer",
        shortBadgeLabel = "Observer",
        tierTag = "Default • Built-in",
        capabilitySummary = "Always ready • Great for everyday animals & backyard spotting",
        trainerDescription = "Your built-in field spotter—always packed and ready offline to recognize everyday pets, garden birds, bugs, and familiar wildlife in a snap.",
        isBuiltIn = true,
        packId = null
    ),
    SCOUT_LITE0(
        storageSlug = VisionPackId.SCOUT_LITE0.storageSlug,
        displayName = VisionPackId.SCOUT_LITE0.displayName,
        shortBadgeLabel = VisionPackId.SCOUT_LITE0.shortBadgeLabel,
        tierTag = VisionPackId.SCOUT_LITE0.tierTag,
        capabilitySummary = VisionPackId.SCOUT_LITE0.hardwareProfile,
        trainerDescription = VisionPackId.SCOUT_LITE0.trainerDescription,
        isBuiltIn = false,
        packId = VisionPackId.SCOUT_LITE0
    ),
    RANGER_LITE2(
        storageSlug = VisionPackId.RANGER_LITE2.storageSlug,
        displayName = VisionPackId.RANGER_LITE2.displayName,
        shortBadgeLabel = VisionPackId.RANGER_LITE2.shortBadgeLabel,
        tierTag = VisionPackId.RANGER_LITE2.tierTag,
        capabilitySummary = VisionPackId.RANGER_LITE2.hardwareProfile,
        trainerDescription = VisionPackId.RANGER_LITE2.trainerDescription,
        isBuiltIn = false,
        packId = VisionPackId.RANGER_LITE2
    );

    companion object {
        val orderedModels: List<OfflineVisionModel> = listOf(OBSERVER, SCOUT_LITE0, RANGER_LITE2)

        fun fromPackId(packId: VisionPackId?): OfflineVisionModel = when (packId) {
            null -> OBSERVER
            VisionPackId.SCOUT_LITE0 -> SCOUT_LITE0
            VisionPackId.RANGER_LITE2 -> RANGER_LITE2
        }

        fun fromStorageSlug(raw: String?): OfflineVisionModel? =
            entries.firstOrNull {
                it.storageSlug.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            }
    }
}

sealed interface VisionPackState {
    data object NotInstalled : VisionPackState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : VisionPackState
    data class Ready(val modelPath: String, val sizeBytes: Long) : VisionPackState
    data class Error(val message: String) : VisionPackState
}

data class ThreadBenchmarkResult(
    val packId: VisionPackId,
    val engineLabel: String,
    val numThreads: Int,
    val modelLoadMs: Long,
    val avgMs: Long,
    val minMs: Long,
    val maxMs: Long,
    val topPrediction: String
)

sealed interface VisionBenchmarkState {
    data object Idle : VisionBenchmarkState
    data class Running(val engineLabel: String, val progressNote: String? = null) : VisionBenchmarkState
    data class Completed(
        val engineLabel: String,
        val avgMs: Long,
        val minMs: Long,
        val maxMs: Long,
        val topPrediction: String,
        val ramDeltaMb: Float,
        val passedTarget: Boolean,
        val threadSweepResults: List<ThreadBenchmarkResult> = emptyList(),
        val skippedPacksNote: String? = null
    ) : VisionBenchmarkState
    data class Failed(val message: String) : VisionBenchmarkState
}

data class VisionCatalogState(
    val packs: Map<VisionPackId, VisionPackState> = VisionPackId.orderedCatalog.associateWith { VisionPackState.NotInstalled },
    val activePackId: VisionPackId? = null,
    val activeModel: OfflineVisionModel = OfflineVisionModel.fromPackId(activePackId),
    val availableFreeBytes: Long = 0L,
    val legacyGemmaBytesOnDisk: Long = 0L,
    val benchmarkState: VisionBenchmarkState = VisionBenchmarkState.Idle
) {
    val activeSpec: VisionPackId?
        get() = activeModel.packId?.takeIf { packs[it] is VisionPackState.Ready }

    val isActiveModelReady: Boolean
        get() = when (val packId = activeModel.packId) {
            null -> true
            else -> packs[packId] is VisionPackState.Ready
        }

    val primaryDownloading: Pair<VisionPackId, VisionPackState.Downloading>?
        get() = VisionPackId.orderedCatalog.firstNotNullOfOrNull { id ->
            (packs[id] as? VisionPackState.Downloading)?.let { id to it }
        }

    val primaryError: Pair<VisionPackId, VisionPackState.Error>?
        get() = VisionPackId.orderedCatalog.firstNotNullOfOrNull { id ->
            (packs[id] as? VisionPackState.Error)?.let { id to it }
        }

    val installedCount: Int
        get() = packs.values.count { it is VisionPackState.Ready }
}

data class ReadyVisionPack(
    val spec: VisionPackId,
    val modelPath: String,
    val sizeBytes: Long
)

sealed interface ActiveOfflineScanTarget {
    val model: OfflineVisionModel

    data object Observer : ActiveOfflineScanTarget {
        override val model: OfflineVisionModel = OfflineVisionModel.OBSERVER
    }

    data class VisionPackReady(
        override val model: OfflineVisionModel,
        val pack: ReadyVisionPack
    ) : ActiveOfflineScanTarget

    data class VisionPackUnavailable(
        override val model: OfflineVisionModel,
        val reason: String
    ) : ActiveOfflineScanTarget
}

class OfflineVisionPackManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val packsDir: File = File(appContext.filesDir, "vision_packs").apply { mkdirs() }
    private val legacyModelsDir: File = File(appContext.filesDir, "models")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val downloadJobs = ConcurrentHashMap<VisionPackId, Job>()

    private val _catalogState = MutableStateFlow(VisionCatalogState())
    val catalogState: StateFlow<VisionCatalogState> = _catalogState.asStateFlow()

    init {
        refreshStatus()
    }

    private fun packFileFor(spec: VisionPackId): File = File(packsDir, spec.fileName)
    private fun partFileFor(spec: VisionPackId): File = File(packsDir, "${spec.fileName}.part")

    fun refreshStatus() {
        val freeBytes = queryAvailableBytes()
        val legacyBytes = computeLegacyGemmaBytes()
        val currentPacks = _catalogState.value.packs
        val updatedPacks = LinkedHashMap<VisionPackId, VisionPackState>()

        for (spec in VisionPackId.orderedCatalog) {
            val activeJob = downloadJobs[spec]
            if (activeJob?.isActive == true) {
                updatedPacks[spec] = currentPacks[spec] ?: VisionPackState.Downloading(0L, spec.approxBytes)
                continue
            }
            val file = packFileFor(spec)
            if (file.exists() && file.length() >= spec.minValidBytes) {
                updatedPacks[spec] = VisionPackState.Ready(
                    modelPath = file.absolutePath,
                    sizeBytes = file.length()
                )
            } else {
                if (file.exists() && file.length() < spec.minValidBytes) {
                    file.delete()
                }
                val existing = currentPacks[spec]
                updatedPacks[spec] = if (existing is VisionPackState.Error) existing else VisionPackState.NotInstalled
            }
        }

        val resolvedActiveModel = resolveActiveModel(updatedPacks)
        persistActiveModel(resolvedActiveModel)

        _catalogState.update { prev ->
            prev.copy(
                packs = updatedPacks,
                activePackId = resolvedActiveModel.packId,
                activeModel = resolvedActiveModel,
                availableFreeBytes = freeBytes,
                legacyGemmaBytesOnDisk = legacyBytes
            )
        }
    }

    private fun resolveActiveModel(packs: Map<VisionPackId, VisionPackState>): OfflineVisionModel {
        val explicitModel = OfflineVisionModel.fromStorageSlug(prefs.getString(KEY_ACTIVE_MODEL_ID, null))
        if (explicitModel != null) {
            return explicitModel
        }
        val legacyPack = VisionPackId.fromStorageSlug(prefs.getString(KEY_ACTIVE_PACK_ID, null))
        if (legacyPack != null && packs[legacyPack] is VisionPackState.Ready) {
            return OfflineVisionModel.fromPackId(legacyPack)
        }
        return OfflineVisionModel.OBSERVER
    }

    private fun persistActiveModel(model: OfflineVisionModel) {
        val editor = prefs.edit()
        editor.putString(KEY_ACTIVE_MODEL_ID, model.storageSlug)
        if (model.packId != null) {
            editor.putString(KEY_ACTIVE_PACK_ID, model.packId.storageSlug)
        } else {
            editor.remove(KEY_ACTIVE_PACK_ID)
        }
        editor.apply()
    }

    fun setActiveModel(model: OfflineVisionModel): Boolean {
        val packId = model.packId
        if (packId == null) {
            persistActiveModel(OfflineVisionModel.OBSERVER)
            _catalogState.update { state ->
                state.copy(
                    activePackId = null,
                    activeModel = OfflineVisionModel.OBSERVER
                )
            }
            ScanTraceStore.i(TAG, "Equipped offline vision model: ${model.displayName}")
            return true
        }

        val file = packFileFor(packId)
        val isReady = _catalogState.value.packs[packId] is VisionPackState.Ready ||
            (file.exists() && file.length() >= packId.minValidBytes)
        if (!isReady) {
            ScanTraceStore.w(TAG, "Cannot equip ${packId.shortBadgeLabel}: vision pack not downloaded")
            return false
        }
        persistActiveModel(model)
        _catalogState.update { state ->
            val ensuredReady = if (state.packs[packId] is VisionPackState.Ready) {
                state.packs
            } else {
                state.packs.toMutableMap().apply {
                    put(packId, VisionPackState.Ready(file.absolutePath, file.length()))
                }
            }
            state.copy(
                packs = ensuredReady,
                activePackId = packId,
                activeModel = model
            )
        }
        ScanTraceStore.i(TAG, "Equipped offline vision pack: ${packId.displayName}")
        return true
    }

    fun setActivePack(packId: VisionPackId): Boolean =
        setActiveModel(OfflineVisionModel.fromPackId(packId))

    fun activeScanTarget(traceId: String? = null): ActiveOfflineScanTarget {
        val snapshot = _catalogState.value
        val activeModel = snapshot.activeModel
        val packId = activeModel.packId ?: return ActiveOfflineScanTarget.Observer

        val state = snapshot.packs[packId]
        if (state is VisionPackState.Ready) {
            val stateFile = File(state.modelPath)
            if (stateFile.exists() && stateFile.length() >= packId.minValidBytes) {
                return ActiveOfflineScanTarget.VisionPackReady(
                    model = activeModel,
                    pack = ReadyVisionPack(packId, state.modelPath, state.sizeBytes)
                )
            }
        }

        val diskFile = packFileFor(packId)
        if (diskFile.exists() && diskFile.length() >= packId.minValidBytes) {
            refreshStatus()
            return ActiveOfflineScanTarget.VisionPackReady(
                model = activeModel,
                pack = ReadyVisionPack(packId, diskFile.absolutePath, diskFile.length())
            )
        }

        ScanTraceStore.w(
            TAG,
            "${activeModel.shortBadgeLabel} is equipped, but its model file is missing or incomplete",
            traceId
        )
        refreshStatus()
        return ActiveOfflineScanTarget.VisionPackUnavailable(
            model = activeModel,
            reason = "${activeModel.shortBadgeLabel} is currently equipped, but its offline model file is missing or incomplete."
        )
    }

    fun readyPackForScan(traceId: String? = null): ReadyVisionPack? =
        (activeScanTarget(traceId) as? ActiveOfflineScanTarget.VisionPackReady)?.pack

    fun readyPackForId(packId: VisionPackId): ReadyVisionPack? {
        val state = _catalogState.value.packs[packId]
        if (state is VisionPackState.Ready) {
            val stateFile = File(state.modelPath)
            if (stateFile.exists() && stateFile.length() >= packId.minValidBytes) {
                return ReadyVisionPack(packId, state.modelPath, state.sizeBytes)
            }
        }
        val diskFile = packFileFor(packId)
        if (diskFile.exists() && diskFile.length() >= packId.minValidBytes) {
            return ReadyVisionPack(packId, diskFile.absolutePath, diskFile.length())
        }
        return null
    }

    fun startDownload(packId: VisionPackId, isAuthenticated: Boolean = true): Boolean {
        if (downloadJobs[packId]?.isActive == true) return true
        val targetFile = packFileFor(packId)
        val tempFile = partFileFor(packId)

        if (targetFile.exists() && targetFile.length() >= packId.minValidBytes) {
            refreshStatus()
            return true
        }

        if (!isAuthenticated) {
            ScanTraceStore.w(TAG, "Blocked ${packId.shortBadgeLabel} download: Google sign-in required")
            return false
        }

        val freeBytes = queryAvailableBytes()
        if (freeBytes < packId.requiredFreeBytes) {
            val msg = "Need at least ${formatReadableSize(packId.requiredFreeBytes)} of Bag space " +
                "to download ${packId.shortBadgeLabel} (${formatReadableSize(freeBytes)} free)."
            ScanTraceStore.w(TAG, msg)
            updatePackState(packId, VisionPackState.Error(msg))
            return false
        }

        ScanTraceStore.i(TAG, "Downloading ${packId.displayName} (${packId.quantizationLabel}) from Google MediaPipe GCS")
        val job = scope.launch {
            updatePackState(packId, VisionPackState.Downloading(0L, packId.approxBytes))
            try {
                if (tempFile.exists()) tempFile.delete()
                val request = Request.Builder()
                    .url(packId.downloadUrl)
                    .header("User-Agent", "${AppConfig.APP_NAME}-Android/1.0")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            "Download server returned HTTP ${response.code} for ${packId.shortBadgeLabel}."
                        )
                    }
                    val body = response.body
                        ?: throw IllegalStateException("Empty download response for ${packId.shortBadgeLabel}.")
                    val contentLength = body.contentLength().takeIf { it > 0L } ?: packId.approxBytes

                    var downloaded = 0L
                    var lastEmitMs = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                if (coroutineContext[Job]?.isActive != true) {
                                    throw CancellationException("Download cancelled")
                                }
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 100L) {
                                    lastEmitMs = now
                                    updatePackState(packId, VisionPackState.Downloading(downloaded, contentLength))
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded < packId.minValidBytes) {
                        tempFile.delete()
                        throw IllegalStateException("Downloaded file was unexpectedly small ($downloaded bytes).")
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    val updatedFree = queryAvailableBytes()
                    downloadJobs.remove(packId)
                    _catalogState.update { state ->
                        val nextPacks = state.packs.toMutableMap().apply {
                            put(packId, VisionPackState.Ready(targetFile.absolutePath, targetFile.length()))
                        }
                        state.copy(
                            packs = nextPacks,
                            availableFreeBytes = updatedFree
                        )
                    }
                    ScanTraceStore.i(
                        TAG,
                        "${packId.shortBadgeLabel} ready (${targetFile.length()} bytes)"
                    )
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                downloadJobs.remove(packId)
                updatePackState(packId, VisionPackState.NotInstalled)
                refreshStatus()
                throw e
            } catch (e: Exception) {
                ScanTraceStore.e(TAG, "Failed downloading ${packId.shortBadgeLabel}", throwable = e)
                tempFile.delete()
                downloadJobs.remove(packId)
                updatePackState(
                    packId,
                    VisionPackState.Error(
                        "Couldn't download ${packId.shortBadgeLabel}. Check your internet connection and tap Retry."
                    )
                )
            }
        }
        downloadJobs[packId] = job
        return true
    }

    fun cancelDownload(packId: VisionPackId) {
        downloadJobs.remove(packId)?.cancel()
        scope.launch {
            partFileFor(packId).delete()
            updatePackState(packId, VisionPackState.NotInstalled)
            refreshStatus()
        }
    }

    fun deletePack(packId: VisionPackId, onBeforeDelete: suspend (String) -> Unit = {}) {
        downloadJobs.remove(packId)?.cancel()
        val targetFile = packFileFor(packId)
        val partFile = partFileFor(packId)
        scope.launch {
            runCatching { onBeforeDelete(targetFile.absolutePath) }
            partFile.delete()
            targetFile.delete()
            if (_catalogState.value.activeModel.packId == packId) {
                persistActiveModel(OfflineVisionModel.OBSERVER)
            }
            updatePackState(packId, VisionPackState.NotInstalled)
            refreshStatus()
        }
    }

    fun clearLegacyGemmaStorage(onComplete: (Long) -> Unit = {}) {
        scope.launch {
            val freed = computeLegacyGemmaBytes()
            if (legacyModelsDir.exists()) {
                legacyModelsDir.deleteRecursively()
            }
            appContext.cacheDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("litertlm_")) {
                    child.deleteRecursively()
                }
            }
            prefs.edit()
                .remove("hf_access_token")
                .remove("active_gemma_model_id")
                .apply()
            ScanTraceStore.i(TAG, "Cleared legacy Gemma files/caches (freed ~$freed bytes)")
            refreshStatus()
            onComplete(freed)
        }
    }

    fun setBenchmarkState(state: VisionBenchmarkState) {
        _catalogState.update { it.copy(benchmarkState = state) }
    }

    private fun updatePackState(packId: VisionPackId, newState: VisionPackState) {
        val freeBytes = queryAvailableBytes()
        _catalogState.update { state ->
            val nextPacks = state.packs.toMutableMap().apply {
                put(packId, newState)
            }
            state.copy(packs = nextPacks, availableFreeBytes = freeBytes)
        }
    }

    private fun computeLegacyGemmaBytes(): Long {
        var total = 0L
        if (legacyModelsDir.exists()) {
            total += dirSize(legacyModelsDir)
        }
        appContext.cacheDir.listFiles()?.forEach { child ->
            if (child.name.startsWith("litertlm_")) {
                total += dirSize(child)
            }
        }
        return total
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun queryAvailableBytes(): Long = try {
        StatFs(appContext.filesDir.absolutePath).availableBytes
    } catch (_: Exception) {
        0L
    }

    private fun formatReadableSize(bytes: Long): String {
        val mb = bytes / 1_000_000.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    companion object {
        private const val TAG = "OfflineVisionManager"
        private const val PREFS_NAME = "wilddex_vision_prefs"
        private const val KEY_ACTIVE_PACK_ID = "active_vision_pack_id"
        private const val KEY_ACTIVE_MODEL_ID = "active_vision_model_id"
    }
}
