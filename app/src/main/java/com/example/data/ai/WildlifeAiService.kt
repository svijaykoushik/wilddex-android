package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import com.example.AppConfig
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ModelPredictionInput
import com.example.data.classification.MultiLabelSemanticResolver
import com.example.data.classification.ResolutionDiagnostics
import com.example.data.classification.SoftMaxTaxonomyResolver
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.google.firebase.Firebase
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.ai
import com.google.firebase.ai.ondevice.FirebaseAIOnDevice
import com.google.firebase.ai.ondevice.OnDeviceModelStatus
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageclassifier.ImageClassifier
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

sealed interface WildlifeScanResult {
    data class Identified(val entry: SpeciesEntry) : WildlifeScanResult
    data class LowConfidenceOffline(
        val title: String,
        val message: String,
        val bestConfidenceScore: Float?,
        val bestCandidateName: String? = null,
        val visionModel: OfflineVisionModel = OfflineVisionModel.OBSERVER
    ) : WildlifeScanResult
    data class Error(val title: String, val message: String) : WildlifeScanResult
}

internal data class MlKitLabelPrediction(
    val text: String,
    val confidence: Float,
    val index: Int? = null
)

internal data class MlKitScanReport(
    val labels: List<MlKitLabelPrediction>,
    val summary: String,
    val elapsedMs: Long,
    val error: Throwable? = null
)

internal data class LiteRtPrediction(
    val rawLabel: String,
    val score: Float,
    val index: Int? = null
)

internal data class LiteRtScanReport(
    val packSpec: VisionPackId,
    val predictions: List<LiteRtPrediction>,
    val summary: String,
    val elapsedMs: Long,
    val error: Throwable? = null
)

internal fun interface MlKitLabelRunner {
    suspend fun label(bitmap: Bitmap, traceId: String): MlKitScanReport
}

internal fun interface LiteRtClassifierRunner {
    suspend fun classify(bitmap: Bitmap, readyPack: ReadyVisionPack, traceId: String): LiteRtScanReport
}

private data class HybridOutcome(
    val result: WildlifeScanResult,
    val summary: String
)

@OptIn(PublicPreviewAPI::class)
class WildlifeAiService internal constructor(
    context: Context,
    private val visionPackManager: OfflineVisionPackManager,
    private val mlKitRunnerOverride: MlKitLabelRunner? = null,
    private val liteRtRunnerOverride: LiteRtClassifierRunner? = null
) {
    constructor(context: Context, visionPackManager: OfflineVisionPackManager) : this(
        context = context,
        visionPackManager = visionPackManager,
        mlKitRunnerOverride = null,
        liteRtRunnerOverride = null
    )

    private val appContext = context.applicationContext ?: context

    // Single-thread CPU executor for MediaPipe LiteRT ImageClassifier lifecycle & inference
    private val visionExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "wilddex-litert-vision")
    }
    private val visionDispatcher = visionExecutor.asCoroutineDispatcher()
    private val visionMutex = Mutex()

    private var cachedClassifier: ImageClassifier? = null
    private var cachedClassifierPath: String? = null

    private val classificationIndex: ClassificationIndex by lazy {
        ClassificationIndex.getInstance(appContext)
    }

    private val softMaxResolver: SoftMaxTaxonomyResolver by lazy {
        SoftMaxTaxonomyResolver(classificationIndex)
    }

    private val multiLabelResolver: MultiLabelSemanticResolver by lazy {
        MultiLabelSemanticResolver(classificationIndex)
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(MultiLabelSemanticResolver.OBSERVER_INFERENCE_FLOOR)
                .build()
        )
    }

    private val hybridModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            onDeviceConfig = OnDeviceConfig(
                mode = InferenceMode.PREFER_ON_DEVICE
            )
        )
    }

    suspend fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxSidePx: Int = VisionImagePreprocessor.SCAN_MAX_SIDE_PX,
        traceId: String = "scan"
    ): Bitmap? =
        withContext(Dispatchers.IO) {
            val startMs = SystemClock.elapsedRealtime()
            ScanTraceStore.d(TAG, "Decoding bitmap from uri=$uri (maxSidePx=$maxSidePx)", traceId)
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                    ScanTraceStore.w(
                        TAG,
                        "Bitmap bounds invalid (${boundsOpts.outWidth}x${boundsOpts.outHeight})",
                        traceId
                    )
                    return@withContext null
                }

                val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (longest / (sampleSize * 2) >= maxSidePx) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: run {
                    ScanTraceStore.w(TAG, "BitmapFactory.decodeStream returned null (inSampleSize=$sampleSize)", traceId)
                    return@withContext null
                }

                val argbBitmap = VisionImagePreprocessor.scaleProportionallyToMaxSide(
                    source = rawBitmap,
                    maxSidePx = maxSidePx,
                    recycleSourceIfReplaced = true
                )
                val finalBitmap = applyExifOrientation(context, uri, argbBitmap)
                val elapsedMs = SystemClock.elapsedRealtime() - startMs
                ScanTraceStore.i(
                    TAG,
                    "Decoded bitmap: raw=${boundsOpts.outWidth}x${boundsOpts.outHeight}, " +
                        "inSampleSize=$sampleSize, final=${finalBitmap.width}x${finalBitmap.height} " +
                        "in ${elapsedMs}ms",
                    traceId
                )
                finalBitmap
            } catch (e: Exception) {
                ScanTraceStore.e(TAG, "Failed to read selected photo", traceId, e)
                null
            }
        }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        val transformed = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (transformed !== bitmap) {
            bitmap.recycle()
        }
        return transformed
    }

    suspend fun identifyAnimal(
        bitmap: Bitmap,
        photoUri: String,
        traceId: String = "scan",
        onStageChanged: (String) -> Unit = {}
    ): WildlifeScanResult {
        val totalStartMs = SystemClock.elapsedRealtime()
        val scanTarget = visionPackManager.activeScanTarget(traceId)
        ScanTraceStore.i(
            TAG,
            "Starting offline scan (bitmap=${bitmap.width}x${bitmap.height}, " +
                "equippedModel=${scanTarget.model.shortBadgeLabel})",
            traceId
        )

        if (scanTarget is ActiveOfflineScanTarget.VisionPackUnavailable) {
            ScanTraceStore.w(TAG, "Offline scan blocked: ${scanTarget.reason}", traceId)
            return WildlifeScanResult.Error(
                title = "${scanTarget.model.shortBadgeLabel} Not Ready",
                message = "${scanTarget.reason} Open Settings to re-download ${scanTarget.model.shortBadgeLabel} or switch to Observer."
            )
        }

        // TIER 1: Exclusive On-Device Inference using ONLY the equipped model (Observer OR Scout OR Ranger)
        onStageChanged("Scanning locally with ${scanTarget.model.displayName}...")

        return tryIdentifyExclusively(
            bitmap = bitmap,
            photoUri = photoUri,
            scanTarget = scanTarget,
            totalStartMs = totalStartMs,
            traceId = traceId
        )
    }

    suspend fun identifyWithOnlineFallback(
        bitmap: Bitmap,
        photoUri: String,
        traceId: String = "scan",
        onStageChanged: (String) -> Unit = {}
    ): WildlifeScanResult {
        val totalStartMs = SystemClock.elapsedRealtime()
        ScanTraceStore.i(TAG, "User consented -> running Online Expert (Hybrid Gemini)", traceId)
        onStageChanged("Checking with Online Expert...")
        val hybridOutcome = identifyWithHybridGemini(bitmap, photoUri, traceId)
        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
        val summaryMsg = "Online scan summary (${totalElapsedMs}ms): Tier 2/3 [${hybridOutcome.summary}]"
        if (hybridOutcome.result is WildlifeScanResult.Error) {
            ScanTraceStore.w(TAG, summaryMsg, traceId)
        } else {
            ScanTraceStore.i(TAG, summaryMsg, traceId)
        }
        return hybridOutcome.result
    }

    private suspend fun tryIdentifyExclusively(
        bitmap: Bitmap,
        photoUri: String,
        scanTarget: ActiveOfflineScanTarget,
        totalStartMs: Long,
        traceId: String
    ): WildlifeScanResult {
        return when (scanTarget) {
            is ActiveOfflineScanTarget.Observer -> {
                val mlKitReport = invokeMlKitLabeling(bitmap, traceId)
                if (mlKitReport.error != null) {
                    val elapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                    ScanTraceStore.w(
                        TAG,
                        "Observer inference failed (${elapsedMs}ms): ${mlKitReport.summary}",
                        traceId
                    )
                    return WildlifeScanResult.Error(
                        title = "Observer Scan Failed",
                        message = "Observer couldn't inspect that photo on this device right now. Please try again."
                    )
                }

                val inputs = mlKitReport.labels.map { label ->
                    ModelPredictionInput(
                        index = label.index,
                        rawLabel = label.text,
                        score = label.confidence
                    )
                }
                val resolution = multiLabelResolver.resolve(inputs)
                logDiagnosticsLocally(traceId, "Observer", resolution.diagnostics)

                when (resolution) {
                    is TaxonomicResolutionResult.Accepted -> {
                        val kbStartMs = SystemClock.elapsedRealtime()
                        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
                            resolution = resolution,
                            index = classificationIndex,
                            photoUri = photoUri,
                            aiSource = AiEngineSource.OBSERVER
                        )
                        val kbElapsedMs = SystemClock.elapsedRealtime() - kbStartMs
                        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                        ScanTraceStore.i(
                            TAG,
                            "Observer composed '${entry.commonName}' (${entry.scientificName}) " +
                                "in ${totalElapsedMs}ms: ${resolution.reason} -> node=${resolution.node.id} " +
                                "(observer=${mlKitReport.elapsedMs}ms, kb=${kbElapsedMs}ms)",
                            traceId
                        )
                        WildlifeScanResult.Identified(entry)
                    }
                    is TaxonomicResolutionResult.LowConfidence -> {
                        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                        ScanTraceStore.w(
                            TAG,
                            "Observer below 50% confidence (${totalElapsedMs}ms) -> awaiting user consent before online scan. " +
                                "Reason: ${resolution.reason} (observer=${mlKitReport.elapsedMs}ms [${mlKitReport.summary}])",
                            traceId
                        )
                        WildlifeScanResult.LowConfidenceOffline(
                            title = "Could Not Identify Photo",
                            message = "Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature.",
                            bestConfidenceScore = resolution.bestScore,
                            bestCandidateName = resolution.bestCandidate?.let {
                                OfflineWildlifeKnowledgeBase.formatDisplayName(it)
                            },
                            visionModel = OfflineVisionModel.OBSERVER
                        )
                    }
                }
            }

            is ActiveOfflineScanTarget.VisionPackReady -> {
                val model = scanTarget.model
                val liteRtReport = invokeLiteRtClassifier(bitmap, scanTarget.pack, traceId)
                if (liteRtReport.error != null) {
                    val elapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                    ScanTraceStore.w(
                        TAG,
                        "${model.shortBadgeLabel} inference failed (${elapsedMs}ms) with no ML Kit fallback: ${liteRtReport.summary}",
                        traceId
                    )
                    return WildlifeScanResult.Error(
                        title = "${model.shortBadgeLabel} Scan Failed",
                        message = "${model.shortBadgeLabel} couldn't inspect that photo on this device right now. Try again, re-download ${model.shortBadgeLabel}, or switch to Observer in Settings."
                    )
                }

                val inputs = liteRtReport.predictions.map { pred ->
                    ModelPredictionInput(
                        index = pred.index,
                        rawLabel = pred.rawLabel,
                        score = pred.score
                    )
                }
                val resolution = softMaxResolver.resolve(inputs)
                logDiagnosticsLocally(traceId, model.shortBadgeLabel, resolution.diagnostics)

                when (resolution) {
                    is TaxonomicResolutionResult.Accepted -> {
                        val kbStartMs = SystemClock.elapsedRealtime()
                        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
                            resolution = resolution,
                            index = classificationIndex,
                            photoUri = photoUri,
                            aiSource = AiEngineSource.fromVisionModel(model)
                        )
                        val kbElapsedMs = SystemClock.elapsedRealtime() - kbStartMs
                        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                        ScanTraceStore.i(
                            TAG,
                            "${model.shortBadgeLabel} composed '${entry.commonName}' (${entry.scientificName}) " +
                                "in ${totalElapsedMs}ms: ${resolution.reason} -> node=${resolution.node.id} " +
                                "(${model.shortBadgeLabel}=${liteRtReport.elapsedMs}ms, kb=${kbElapsedMs}ms)",
                            traceId
                        )
                        WildlifeScanResult.Identified(entry)
                    }
                    is TaxonomicResolutionResult.LowConfidence -> {
                        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                        ScanTraceStore.w(
                            TAG,
                            "${model.shortBadgeLabel} below 50% confidence (${totalElapsedMs}ms) -> awaiting user consent before online scan. " +
                                "Reason: ${resolution.reason} (${model.shortBadgeLabel}=${liteRtReport.elapsedMs}ms [${liteRtReport.summary}])",
                            traceId
                        )
                        WildlifeScanResult.LowConfidenceOffline(
                            title = "Could Not Identify Photo",
                            message = "Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature.",
                            bestConfidenceScore = resolution.bestScore,
                            bestCandidateName = resolution.bestCandidate?.let {
                                OfflineWildlifeKnowledgeBase.formatDisplayName(it)
                            },
                            visionModel = model
                        )
                    }
                }
            }

            is ActiveOfflineScanTarget.VisionPackUnavailable -> {
                WildlifeScanResult.Error(
                    title = "${scanTarget.model.shortBadgeLabel} Not Ready",
                    message = "${scanTarget.reason} Open Settings to re-download ${scanTarget.model.shortBadgeLabel} or switch to Observer."
                )
            }
        }
    }

    private fun logDiagnosticsLocally(
        traceId: String,
        engineLabel: String,
        diagnostics: ResolutionDiagnostics
    ) {
        val traceSummary = diagnostics.traces.take(5).joinToString("; ") { t ->
            val idxPart = t.rawIndex?.let { "#$it" } ?: "#?"
            "${t.rawLabel}($idxPart,${(t.score * 100).toInt()}%)=>${t.method}:${t.targetKind}"
        }
        ScanTraceStore.d(
            TAG,
            "$engineLabel index=${diagnostics.datasetVersion}(spec=${diagnostics.specVersion}) " +
                "policy=${diagnostics.policyName} strategy=${diagnostics.strategy} " +
                "excluded=${diagnostics.excludedPredictionCount} fallback=${diagnostics.stringFallbackUsed} " +
                "attrs=${diagnostics.matchedAttributes} [$traceSummary]",
            traceId
        )
    }

    suspend fun runVisionBenchmark(sampleBitmap: Bitmap): VisionBenchmarkState {
        val traceId = "bench"
        val scanTarget = visionPackManager.activeScanTarget(traceId)
        val engineLabel = scanTarget.model.shortBadgeLabel
        if (scanTarget is ActiveOfflineScanTarget.VisionPackUnavailable) {
            ScanTraceStore.w(TAG, "Benchmark aborted: ${scanTarget.reason}", traceId)
            return VisionBenchmarkState.Failed(
                "${scanTarget.model.shortBadgeLabel} isn't ready on this device. Open Settings to re-download it or switch to Observer."
            )
        }
        ScanTraceStore.i(TAG, "Starting speed benchmark ($engineLabel, 1 warm-up + 5 timed runs)", traceId)

        return try {
            val runtime = Runtime.getRuntime()
            val baselineHeapBytes = runtime.totalMemory() - runtime.freeMemory()
            var peakHeapBytes = baselineHeapBytes

            // 1 warm-up run on ONLY the equipped model
            when (scanTarget) {
                is ActiveOfflineScanTarget.Observer -> {
                    val warmup = invokeMlKitLabeling(sampleBitmap, traceId)
                    if (warmup.error != null) throw warmup.error
                }
                is ActiveOfflineScanTarget.VisionPackReady -> {
                    val warmup = invokeLiteRtClassifier(sampleBitmap, scanTarget.pack, traceId)
                    if (warmup.error != null) throw warmup.error
                }
                is ActiveOfflineScanTarget.VisionPackUnavailable -> Unit
            }

            val durationsMs = mutableListOf<Long>()
            var lastTopPrediction = "Red Fox"

            repeat(5) { runIdx ->
                val runStart = SystemClock.elapsedRealtime()
                val bestName = when (scanTarget) {
                    is ActiveOfflineScanTarget.Observer -> {
                        val mlKit = invokeMlKitLabeling(sampleBitmap, traceId)
                        if (mlKit.error != null) throw mlKit.error
                        when (val resolution = multiLabelResolver.resolve(
                            mlKit.labels.map {
                                ModelPredictionInput(index = it.index, rawLabel = it.text, score = it.confidence)
                            }
                        )) {
                            is TaxonomicResolutionResult.Accepted -> {
                                OfflineWildlifeKnowledgeBase.composeEntry(
                                    resolution = resolution,
                                    index = classificationIndex,
                                    photoUri = "",
                                    aiSource = AiEngineSource.OBSERVER
                                ).commonName
                            }
                            is TaxonomicResolutionResult.LowConfidence -> {
                                resolution.bestCandidate?.let {
                                    OfflineWildlifeKnowledgeBase.formatDisplayName(it)
                                } ?: mlKit.labels.maxByOrNull { it.confidence }?.text ?: "Wildlife"
                            }
                        }
                    }
                    is ActiveOfflineScanTarget.VisionPackReady -> {
                        val liteRt = invokeLiteRtClassifier(sampleBitmap, scanTarget.pack, traceId)
                        if (liteRt.error != null) throw liteRt.error
                        when (val resolution = softMaxResolver.resolve(
                            liteRt.predictions.map {
                                ModelPredictionInput(index = it.index, rawLabel = it.rawLabel, score = it.score)
                            }
                        )) {
                            is TaxonomicResolutionResult.Accepted -> {
                                OfflineWildlifeKnowledgeBase.composeEntry(
                                    resolution = resolution,
                                    index = classificationIndex,
                                    photoUri = "",
                                    aiSource = AiEngineSource.fromVisionModel(scanTarget.model)
                                ).commonName
                            }
                            is TaxonomicResolutionResult.LowConfidence -> {
                                resolution.bestCandidate?.let {
                                    OfflineWildlifeKnowledgeBase.formatDisplayName(it)
                                } ?: liteRt.predictions.firstOrNull()?.rawLabel ?: "Wildlife"
                            }
                        }
                    }
                    is ActiveOfflineScanTarget.VisionPackUnavailable -> "Wildlife"
                }
                val elapsed = SystemClock.elapsedRealtime() - runStart
                durationsMs.add(elapsed)
                lastTopPrediction = bestName

                val usedHeap = runtime.totalMemory() - runtime.freeMemory()
                if (usedHeap > peakHeapBytes) peakHeapBytes = usedHeap
                ScanTraceStore.d(TAG, "Benchmark pass #${runIdx + 1}: ${elapsed}ms ($bestName)", traceId)
            }

            val avgMs = durationsMs.average().toLong()
            val minMs = durationsMs.minOrNull() ?: avgMs
            val maxMs = durationsMs.maxOrNull() ?: avgMs
            val ramDeltaMb = ((peakHeapBytes - baselineHeapBytes).coerceAtLeast(0L) / (1024f * 1024f))
            val passed = avgMs <= 500L

            ScanTraceStore.i(
                TAG,
                "Benchmark complete ($engineLabel): avg=${avgMs}ms, min=${minMs}ms, max=${maxMs}ms, " +
                    "heapDelta=${"%.1f".format(Locale.US, ramDeltaMb)}MB, passed=$passed",
                traceId
            )

            VisionBenchmarkState.Completed(
                engineLabel = engineLabel,
                avgMs = avgMs,
                minMs = minMs,
                maxMs = maxMs,
                topPrediction = lastTopPrediction,
                ramDeltaMb = ramDeltaMb,
                passedTarget = passed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            ScanTraceStore.e(TAG, "Benchmark failed ($engineLabel)", traceId, t)
            VisionBenchmarkState.Failed(
                "Couldn't complete the phone speed check with $engineLabel. Please try again."
            )
        }
    }

    private suspend fun invokeMlKitLabeling(bitmap: Bitmap, traceId: String): MlKitScanReport =
        mlKitRunnerOverride?.label(bitmap, traceId) ?: runMlKitLabeling(bitmap, traceId)

    private suspend fun invokeLiteRtClassifier(
        bitmap: Bitmap,
        readyPack: ReadyVisionPack,
        traceId: String
    ): LiteRtScanReport =
        liteRtRunnerOverride?.classify(bitmap, readyPack, traceId)
            ?: runLiteRtClassifier(bitmap, readyPack, traceId)

    private suspend fun runMlKitLabeling(
        bitmap: Bitmap,
        traceId: String
    ): MlKitScanReport = withContext(Dispatchers.Default) {
        val startMs = SystemClock.elapsedRealtime()
        try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val labels = suspendCancellableCoroutine<List<ImageLabel>> { cont ->
                imageLabeler.process(inputImage)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result)
                    }
                    .addOnFailureListener { ex ->
                        if (cont.isActive) cont.resumeWithException(ex)
                    }
            }
            val mappedLabels = labels.map {
                MlKitLabelPrediction(text = it.text, confidence = it.confidence, index = it.index)
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val summary = mappedLabels
                .sortedByDescending { it.confidence }
                .take(5)
                .joinToString(", ") { "${it.text}:${(it.confidence * 100).toInt()}%" }
                .ifBlank { "none" }
            ScanTraceStore.d(TAG, "Observer (${elapsedMs}ms): [$summary]", traceId)
            MlKitScanReport(labels = mappedLabels, summary = summary, elapsedMs = elapsedMs)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            ScanTraceStore.w(TAG, "ML Kit failed after ${elapsedMs}ms", traceId, t)
            MlKitScanReport(labels = emptyList(), summary = "error:${t.message}", elapsedMs = elapsedMs, error = t)
        }
    }

    private suspend fun runLiteRtClassifier(
        bitmap: Bitmap,
        readyPack: ReadyVisionPack,
        traceId: String
    ): LiteRtScanReport = withContext(visionDispatcher) {
        visionMutex.withLock {
            val startMs = SystemClock.elapsedRealtime()
            try {
                val classifier = ensureClassifierLocked(readyPack, traceId)
                val prepared = VisionImagePreprocessor.prepareLiteRtInput(bitmap, readyPack.spec)
                ScanTraceStore.d(
                    TAG,
                    "${readyPack.spec.shortBadgeLabel} preprocess: src=${prepared.sourceWidth}x${prepared.sourceHeight} -> " +
                        "crop=[${prepared.cropRect.left},${prepared.cropRect.top},${prepared.cropRect.right},${prepared.cropRect.bottom}] " +
                        "(${prepared.cropRect.width()}x${prepared.cropRect.height()}) -> " +
                        "tensor=${prepared.targetSizePx}x${prepared.targetSizePx}",
                    traceId
                )
                try {
                    val mpImage = BitmapImageBuilder(prepared.bitmap).build()
                    val classificationResult = classifier.classify(mpImage)
                    val categories = classificationResult
                        .classificationResult()
                        .classifications()
                        .firstOrNull()
                        ?.categories()
                        .orEmpty()

                    val predictions = categories.map { cat ->
                        val raw = cat.categoryName().orEmpty()
                        LiteRtPrediction(
                            rawLabel = raw,
                            score = cat.score(),
                            index = cat.index()
                        )
                    }
                    val elapsedMs = SystemClock.elapsedRealtime() - startMs
                    val summary = predictions.take(4).joinToString(", ") { pred ->
                        val tag = pred.index?.takeIf { it >= 0 }?.let { "#$it ${pred.rawLabel}" } ?: pred.rawLabel
                        "$tag:${(pred.score * 100).toInt()}%"
                    }.ifBlank { "none" }
                    ScanTraceStore.d(
                        TAG,
                        "${readyPack.spec.shortBadgeLabel} (${elapsedMs}ms): [$summary]",
                        traceId
                    )
                    LiteRtScanReport(
                        packSpec = readyPack.spec,
                        predictions = predictions,
                        summary = summary,
                        elapsedMs = elapsedMs
                    )
                } finally {
                    if (prepared.bitmap !== bitmap) {
                        prepared.bitmap.recycle()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val elapsedMs = SystemClock.elapsedRealtime() - startMs
                ScanTraceStore.w(
                    TAG,
                    "${readyPack.spec.shortBadgeLabel} failed after ${elapsedMs}ms",
                    traceId,
                    t
                )
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = emptyList(),
                    summary = "error:${t.message}",
                    elapsedMs = elapsedMs,
                    error = t
                )
            }
        }
    }

    private fun ensureClassifierLocked(
        readyPack: ReadyVisionPack,
        traceId: String
    ): ImageClassifier {
        val current = cachedClassifier
        if (current != null && cachedClassifierPath == readyPack.modelPath) {
            return current
        }
        releaseClassifierLocked()

        val initStartMs = SystemClock.elapsedRealtime()
        val mappedBuffer = loadMappedModelBuffer(File(readyPack.modelPath))
        val baseOptions = BaseOptions.builder()
            .setModelAssetBuffer(mappedBuffer)
            .setDelegate(Delegate.CPU)
            .build()
        val options = ImageClassifier.ImageClassifierOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.IMAGE)
            .setMaxResults(5)
            .setScoreThreshold(0.0f)
            .build()

        val classifier = ImageClassifier.createFromOptions(appContext, options)
        cachedClassifier = classifier
        cachedClassifierPath = readyPack.modelPath
        ScanTraceStore.i(
            TAG,
            "Initialized ${readyPack.spec.shortBadgeLabel} (CPU INT8) in ${SystemClock.elapsedRealtime() - initStartMs}ms",
            traceId
        )
        return classifier
    }

    private fun loadMappedModelBuffer(file: File): MappedByteBuffer {
        RandomAccessFile(file, "r").use { raf ->
            raf.channel.use { channel ->
                return channel.map(FileChannel.MapMode.READ_ONLY, 0L, channel.size())
            }
        }
    }

    private suspend fun identifyWithHybridGemini(
        bitmap: Bitmap,
        photoUri: String,
        traceId: String
    ): HybridOutcome {
        val nanoStatusLabel = checkOnDeviceNanoStatusLabel(traceId)
        val startMs = SystemClock.elapsedRealtime()
        ScanTraceStore.i(
            TAG,
            "Calling Firebase AI Logic hybridModel (model=gemini-3.8-flash, mode=PREFER_ON_DEVICE, " +
                "nanoStatus=$nanoStatusLabel, bitmap=${bitmap.width}x${bitmap.height})",
            traceId
        )
        return try {
            val objectResponse = withTimeout(30_000L) {
                hybridModel.generateObject(
                    GeneratedSpecies.firebaseAISchema(),
                    content {
                        image(bitmap)
                        text(
                            "You are ${AppConfig.APP_NAME}, a friendly ${AppConfig.APP_NAME}-style wildlife guide for everyday explorers. " +
                                "Identify the real-world animal in this photo using plain, engaging language. " +
                                "If no real animal is clearly visible (for example, it is only a blank wall, text, or too blurry), " +
                                "set isAnimalPresent to false and give a helpful tip in errorReason."
                        )
                    }
                )
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val inferenceSource = objectResponse.response.inferenceSource
            ScanTraceStore.i(
                TAG,
                "Hybrid Gemini responded in ${elapsedMs}ms (inferenceSource=$inferenceSource)",
                traceId
            )

            val generated = objectResponse.getObject()
                ?: run {
                    return HybridOutcome(
                        result = WildlifeScanResult.Error(
                            title = "No Animal Spotted",
                            message = "${AppConfig.APP_NAME} couldn't match a clear animal in that photo. Try a closer, well-lit shot of the animal."
                        ),
                        summary = "Nano=$nanoStatusLabel -> $inferenceSource returned empty object"
                    )
                }

            if (!generated.isAnimalPresent) {
                val reason = generated.errorReason?.takeIf { it.isNotBlank() }
                    ?: "We couldn't clearly see an animal in that photo."
                return HybridOutcome(
                    result = WildlifeScanResult.Error(
                        title = "No Animal Spotted",
                        message = "$reason Try picking a brighter, closer photo or test a sample creature below."
                    ),
                    summary = "Nano=$nanoStatusLabel -> $inferenceSource rejected photo (no animal)"
                )
            }

            val source = when (inferenceSource) {
                InferenceSource.ON_DEVICE -> AiEngineSource.GEMINI_NANO
                InferenceSource.IN_CLOUD -> AiEngineSource.GEMINI_CLOUD
                else -> AiEngineSource.GEMINI_CLOUD
            }

            val commonName = generated.commonName.ifBlank { "Wild Creature" }.take(80)
            val scientificName = generated.scientificName.ifBlank { "Wildlife Species" }.take(100)
            val rarity = Rarity.fromRaw(generated.rarity.name).name
            val habitat = generated.habitat.ifBlank { "Outdoors" }.take(160)
            val diet = generated.diet.ifBlank { "Varied" }.take(80)
            val shortDescription = generated.shortDescription
                .ifBlank { "Discovered via ${AppConfig.APP_NAME} Photo Scan." }
                .take(500)

            val abilities = generated.abilities
                .filter { it.name.isNotBlank() }
                .take(3)
                .map { Ability(name = it.name.take(60), level = it.level.toFloat().coerceIn(0.1f, 1.0f)) }

            val moves = generated.moves
                .filter { it.name.isNotBlank() }
                .take(3)
                .map { Move(name = it.name.take(60), type = it.type.ifBlank { "Natural" }.take(40)) }

            val lore = Lore(
                scientific = generated.lore.scientific.ifBlank { shortDescription },
                folklore = generated.lore.folklore.ifBlank { "Admired by nature watchers everywhere." },
                poetic = generated.lore.poetic.ifBlank { "A vibrant spark of the living wild." }
            )

            HybridOutcome(
                result = WildlifeScanResult.Identified(
                    SpeciesEntry(
                        speciesKey = buildSlug(commonName),
                        commonName = commonName,
                        scientificName = scientificName,
                        rarity = rarity,
                        habitat = habitat,
                        diet = diet,
                        shortDescription = shortDescription,
                        abilities = abilities.ifEmpty { listOf(Ability("Adaptability", 0.75f)) },
                        moves = moves.ifEmpty { listOf(Move("Wild Dash", "Natural")) },
                        lore = lore,
                        favorite = false,
                        sourceType = "scanned",
                        aiSource = source.storageKey,
                        photoUri = photoUri,
                        identificationDetails = IdentificationProvenanceBuilder.buildForGemini(
                            aiSource = source,
                            resolvedCommonName = commonName,
                            resolvedScientificName = scientificName
                        )
                    )
                ),
                summary = "Nano=$nanoStatusLabel -> ${source.badgeLabel} succeeded ($commonName)"
            )
        } catch (e: TimeoutCancellationException) {
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            ScanTraceStore.e(TAG, "Hybrid Gemini timed out after ${elapsedMs}ms", traceId, e)
            HybridOutcome(
                result = WildlifeScanResult.Error(
                    title = "Scan Timed Out",
                    message = "No clear animal matched offline and the fallback check timed out. Try a clearer close-up photo."
                ),
                summary = "Nano=$nanoStatusLabel -> Timed out after ${elapsedMs}ms"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            val errType = e::class.simpleName ?: e::class.java.simpleName
            val errDetail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.message ?: "connection error"
            ScanTraceStore.e(TAG, "Hybrid Gemini fallback failed after ${elapsedMs}ms", traceId, e)
            val friendlyMessage = when {
                errDetail.contains("network", ignoreCase = true) ||
                    errDetail.contains("Unable to resolve host", ignoreCase = true) ->
                    "No animal matched locally and you appear to be offline. Try a clearer animal photo or switch offline models in Settings."
                else ->
                    "Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature."
            }
            HybridOutcome(
                result = WildlifeScanResult.Error(
                    title = "Could Not Identify Photo",
                    message = friendlyMessage
                ),
                summary = "Nano=$nanoStatusLabel -> Fallback failed ($errType: $errDetail)"
            )
        }
    }

    private suspend fun checkOnDeviceNanoStatusLabel(traceId: String): String {
        val checked = withTimeoutOrNull(1_500L) {
            try {
                FirebaseAIOnDevice.checkStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val statusLabel = when (checked) {
            OnDeviceModelStatus.AVAILABLE -> "AVAILABLE"
            OnDeviceModelStatus.DOWNLOADABLE -> "DOWNLOADABLE"
            OnDeviceModelStatus.DOWNLOADING -> "DOWNLOADING"
            OnDeviceModelStatus.UNAVAILABLE -> "UNAVAILABLE"
            else -> "UNKNOWN"
        }
        ScanTraceStore.i(TAG, "Tier 2 Gemini Nano pre-check=$statusLabel", traceId)
        return statusLabel
    }

    suspend fun releaseVisionClassifier(onlyIfPathMatches: String? = null) = withContext(visionDispatcher) {
        if (onlyIfPathMatches != null && cachedClassifierPath != onlyIfPathMatches) {
            return@withContext
        }
        visionMutex.withLock {
            if (onlyIfPathMatches == null || cachedClassifierPath == onlyIfPathMatches) {
                releaseClassifierLocked()
            }
        }
    }

    fun close() {
        ScanTraceStore.d(TAG, "Closing WildlifeAiService resources")
        visionExecutor.execute {
            releaseClassifierLocked()
            runCatching { imageLabeler.close() }
        }
        visionExecutor.shutdown()
    }

    private fun releaseClassifierLocked() {
        val classifier = cachedClassifier
        cachedClassifier = null
        cachedClassifierPath = null
        if (classifier != null) {
            runCatching { classifier.close() }
        }
    }

    private fun buildSlug(commonName: String): String =
        commonName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "wild_creature" }

    private companion object {
        const val TAG = "WildlifeAiService"
    }
}
