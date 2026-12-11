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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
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
    val error: Throwable? = null,
    val numThreads: Int = 1,
    val modelLoadMs: Long = 0L,
    val inferenceMs: Long = elapsedMs
)

internal fun defaultLiteRtNumThreads(
    availableProcessors: Int = Runtime.getRuntime().availableProcessors()
): Int = (availableProcessors / 2).coerceIn(1, 4)

internal fun dequantizeUint8Score(
    rawByte: Byte,
    scale: Float,
    zeroPoint: Int
): Float {
    val unsigned = rawByte.toInt() and 0xFF
    val effectiveScale = if (scale > 0f) scale else 1f / 256f
    return (unsigned - zeroPoint) * effectiveScale
}

internal fun extractTopKPredictions(
    rawBytes: ByteArray,
    numClasses: Int,
    scale: Float,
    zeroPoint: Int,
    labels: List<String>,
    k: Int = 5
): List<LiteRtPrediction> {
    val count = minOf(numClasses, rawBytes.size)
    val topK = minOf(k, count)
    if (topK <= 0) return emptyList()

    val bestIndices = IntArray(topK) { -1 }
    val bestScores = FloatArray(topK) { Float.NEGATIVE_INFINITY }

    for (clsIdx in 0 until count) {
        val score = dequantizeUint8Score(rawBytes[clsIdx], scale, zeroPoint)
        if (score <= bestScores[topK - 1]) {
            continue
        }
        var insertPos = topK - 1
        while (insertPos > 0 && score > bestScores[insertPos - 1]) {
            bestScores[insertPos] = bestScores[insertPos - 1]
            bestIndices[insertPos] = bestIndices[insertPos - 1]
            insertPos--
        }
        bestScores[insertPos] = score
        bestIndices[insertPos] = clsIdx
    }

    val results = ArrayList<LiteRtPrediction>(topK)
    for (slot in 0 until topK) {
        val idx = bestIndices[slot]
        if (idx < 0) break
        results.add(
            LiteRtPrediction(
                rawLabel = labels.getOrNull(idx).orEmpty(),
                score = bestScores[slot],
                index = idx
            )
        )
    }
    return results
}

private fun findZipLocalFileHeaderOffset(bytes: ByteArray): Int {
    val limit = bytes.size - 4
    for (i in 0..limit) {
        if (bytes[i] == 0x50.toByte() &&
            bytes[i + 1] == 0x4B.toByte() &&
            bytes[i + 2] == 0x03.toByte() &&
            bytes[i + 3] == 0x04.toByte()
        ) {
            return i
        }
    }
    return -1
}

internal fun loadLabelsFromModelZip(modelFile: File): List<String> {
    if (!modelFile.exists() || !modelFile.isFile) {
        throw IllegalStateException("Model file does not exist: ${modelFile.absolutePath}")
    }
    val bytes = modelFile.readBytes()
    val lfhOffset = findZipLocalFileHeaderOffset(bytes)
    if (lfhOffset < 0) {
        throw IllegalStateException(
            "Missing ZIP local file header signature (50 4B 03 04) in ${modelFile.name}"
        )
    }

    ZipInputStream(ByteArrayInputStream(bytes, lfhOffset, bytes.size - lfhOffset)).use { zipStream ->
        while (true) {
            val entry = zipStream.nextEntry ?: break
            if (!entry.isDirectory &&
                (entry.name == "labels_without_background.txt" || entry.name.endsWith("/labels_without_background.txt"))
            ) {
                val rawContent = zipStream.readBytes().toString(Charsets.UTF_8)
                val labels = rawContent
                    .split('\n')
                    .map { it.trimEnd('\r').trim() }
                    .dropLastWhile { it.isEmpty() }
                if (labels.isEmpty()) {
                    throw IllegalStateException("'labels_without_background.txt' is empty in ${modelFile.name}")
                }
                return labels
            }
        }
    }
    throw IllegalStateException("Missing 'labels_without_background.txt' in ${modelFile.name}")
}

/**
 * Maps each raw channel value 0..255 to the quantized UINT8 input byte for EfficientNet-Lite:
 * normalize as (p - 127) / 128, then quantize with the input tensor's scale and zeroPoint.
 */
internal fun buildEfficientNetLiteInputLut(
    scale: Float,
    zeroPoint: Int
): ByteArray {
    require(scale > 0f) { "Input tensor quantization scale must be positive, was $scale" }
    return ByteArray(256) { p ->
        val normalized = (p - 127) / 128f
        (normalized / scale + zeroPoint).roundToInt().coerceIn(0, 255).toByte()
    }
}

internal fun writeArgbBitmapToRgbByteBuffer(
    bitmap: Bitmap,
    pixelScratch: IntArray,
    dest: ByteBuffer,
    inputLut: ByteArray
) {
    val width = bitmap.width
    val height = bitmap.height
    val pixelCount = width * height
    require(pixelScratch.size >= pixelCount) {
        "pixelScratch size ${pixelScratch.size} < $pixelCount"
    }
    require(dest.capacity() >= pixelCount * 3) {
        "dest ByteBuffer capacity ${dest.capacity()} < ${pixelCount * 3}"
    }
    bitmap.getPixels(pixelScratch, 0, width, 0, 0, width, height)
    dest.clear()
    for (i in 0 until pixelCount) {
        val argb = pixelScratch[i]
        dest.put(inputLut[(argb shr 16) and 0xFF])
        dest.put(inputLut[(argb shr 8) and 0xFF])
        dest.put(inputLut[argb and 0xFF])
    }
    dest.rewind()
}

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

private data class LoadedInterpreterBundle(
    val interpreter: Interpreter,
    val inputLut: ByteArray,
    val labels: List<String>,
    val numClasses: Int,
    val outputNumBytes: Int,
    val outputScale: Float,
    val outputZeroPoint: Int,
    val modelLoadMs: Long
)

@OptIn(PublicPreviewAPI::class)
class WildlifeAiService internal constructor(
    context: Context,
    private val visionPackManager: OfflineVisionPackManager,
    private val mlKitRunnerOverride: MlKitLabelRunner? = null,
    private val liteRtRunnerOverride: LiteRtClassifierRunner? = null,
    private val numThreadsProvider: () -> Int = { defaultLiteRtNumThreads() }
) {
    constructor(context: Context, visionPackManager: OfflineVisionPackManager) : this(
        context = context,
        visionPackManager = visionPackManager,
        mlKitRunnerOverride = null,
        liteRtRunnerOverride = null,
        numThreadsProvider = { defaultLiteRtNumThreads() }
    )

    private val appContext = context.applicationContext ?: context

    // Single-thread CPU executor for LiteRT Interpreter lifecycle & inference
    private val visionExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "wilddex-litert-vision")
    }
    private val visionDispatcher = visionExecutor.asCoroutineDispatcher()
    private val visionMutex = Mutex()

    @Volatile
    private var isClosed: Boolean = false

    private var cachedInterpreter: Interpreter? = null
    private var cachedInterpreterPath: String? = null
    private var cachedInterpreterThreads: Int? = null
    private var cachedInputLut: ByteArray? = null
    private var cachedNumClasses: Int = 1000
    private var cachedOutputNumBytes: Int = 1000
    private var cachedOutputScale: Float = 1f / 256f
    private var cachedOutputZeroPoint: Int = 0
    private var cachedLabelsPath: String? = null
    private var cachedLabels: List<String> = emptyList()

    private var reusablePixelScratch: IntArray? = null
    private var reusableInputBuffer: ByteBuffer? = null
    private var reusableOutputBuffer: ByteBuffer? = null
    private var reusableOutputBytes: ByteArray? = null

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

    suspend fun preloadOfflineResources() {
        if (isClosed) return
        val preloadStartMs = SystemClock.elapsedRealtime()
        coroutineScope {
            val indexJob = launch(Dispatchers.IO) {
                runCatching {
                    val t0 = SystemClock.elapsedRealtime()
                    classificationIndex
                    softMaxResolver
                    multiLabelResolver
                    ScanTraceStore.i(
                        TAG,
                        "Preloaded ClassificationIndex in ${SystemClock.elapsedRealtime() - t0}ms",
                        "preload"
                    )
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    ScanTraceStore.w(TAG, "ClassificationIndex preload failed", "preload", err)
                }
            }

            val modelJob = launch(Dispatchers.IO) {
                val scanTarget = visionPackManager.activeScanTarget("preload")
                if (scanTarget is ActiveOfflineScanTarget.VisionPackReady &&
                    liteRtRunnerOverride == null &&
                    !isClosed
                ) {
                    val threads = numThreadsProvider()
                    runCatching {
                        withContext(visionDispatcher) {
                            visionMutex.withLock {
                                if (!isClosed) {
                                    ensureInterpreterLocked(scanTarget.pack, threads, "preload")
                                }
                            }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        ScanTraceStore.w(
                            TAG,
                            "Equipped model preload skipped/failed for ${scanTarget.model.shortBadgeLabel}",
                            "preload",
                            err
                        )
                    }
                }
            }

            indexJob.join()
            modelJob.join()
        }
        ScanTraceStore.d(
            TAG,
            "Startup preload finished in ${SystemClock.elapsedRealtime() - preloadStartMs}ms",
            "preload"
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
                        "${model.shortBadgeLabel} inference failed (threads=${liteRtReport.numThreads}, " +
                            "modelLoad=${liteRtReport.modelLoadMs}ms, inference=${liteRtReport.inferenceMs}ms, " +
                            "totalScan=${elapsedMs}ms) with no ML Kit fallback: ${liteRtReport.summary}",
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
                                "(threads=${liteRtReport.numThreads}, modelLoad=${liteRtReport.modelLoadMs}ms, " +
                                "inference=${liteRtReport.inferenceMs}ms, ${model.shortBadgeLabel}=${liteRtReport.elapsedMs}ms, " +
                                "kb=${kbElapsedMs}ms, totalScan=${totalElapsedMs}ms)",
                            traceId
                        )
                        WildlifeScanResult.Identified(entry)
                    }
                    is TaxonomicResolutionResult.LowConfidence -> {
                        val totalElapsedMs = SystemClock.elapsedRealtime() - totalStartMs
                        ScanTraceStore.w(
                            TAG,
                            "${model.shortBadgeLabel} below 50% confidence (${totalElapsedMs}ms) -> awaiting user consent before online scan. " +
                                "Reason: ${resolution.reason} (threads=${liteRtReport.numThreads}, " +
                                "modelLoad=${liteRtReport.modelLoadMs}ms, inference=${liteRtReport.inferenceMs}ms, " +
                                "${model.shortBadgeLabel}=${liteRtReport.elapsedMs}ms, totalScan=${totalElapsedMs}ms [${liteRtReport.summary}])",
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

    suspend fun runVisionBenchmark(
        sampleBitmap: Bitmap,
        threadCounts: List<Int> = emptyList(),
        includeAllInstalledPacks: Boolean = false
    ): VisionBenchmarkState {
        val traceId = "bench"
        val scanTarget = visionPackManager.activeScanTarget(traceId)
        val engineLabel = scanTarget.model.shortBadgeLabel
        if (scanTarget is ActiveOfflineScanTarget.VisionPackUnavailable) {
            ScanTraceStore.w(TAG, "Benchmark aborted: ${scanTarget.reason}", traceId)
            return VisionBenchmarkState.Failed(
                "${scanTarget.model.shortBadgeLabel} isn't ready on this device. Open Settings to re-download it or switch to Observer."
            )
        }
        val activeThreads = numThreadsProvider()
        ScanTraceStore.i(
            TAG,
            "Starting speed benchmark ($engineLabel, threads=$activeThreads, 1 warm-up + 5 timed runs, " +
                "sweep=${if (includeAllInstalledPacks) threadCounts.joinToString(",") else "off"})",
            traceId
        )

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
                    val warmup = invokeLiteRtClassifier(sampleBitmap, scanTarget.pack, traceId, activeThreads)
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
                        resolveObserverBenchmarkName(mlKit)
                    }
                    is ActiveOfflineScanTarget.VisionPackReady -> {
                        val liteRt = invokeLiteRtClassifier(sampleBitmap, scanTarget.pack, traceId, activeThreads)
                        if (liteRt.error != null) throw liteRt.error
                        resolveLiteRtBenchmarkName(liteRt, scanTarget.model)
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

            val threadSweepResults = mutableListOf<ThreadBenchmarkResult>()
            val missingPacks = mutableListOf<String>()

            if (includeAllInstalledPacks && threadCounts.isNotEmpty()) {
                for (packId in VisionPackId.orderedCatalog) {
                    val readyPack = visionPackManager.readyPackForId(packId)
                    if (readyPack == null) {
                        missingPacks.add(packId.shortBadgeLabel)
                        continue
                    }
                    val packModel = OfflineVisionModel.fromPackId(packId)
                    for (threads in threadCounts) {
                        if (liteRtRunnerOverride == null) {
                            releaseVisionClassifier()
                        }
                        val warmup = invokeLiteRtClassifier(sampleBitmap, readyPack, traceId, threads)
                        if (warmup.error != null) throw warmup.error

                        val sweepDurations = mutableListOf<Long>()
                        var sweepTop = lastTopPrediction
                        repeat(5) {
                            val t0 = SystemClock.elapsedRealtime()
                            val report = invokeLiteRtClassifier(sampleBitmap, readyPack, traceId, threads)
                            if (report.error != null) throw report.error
                            sweepTop = resolveLiteRtBenchmarkName(report, packModel)
                            sweepDurations.add(SystemClock.elapsedRealtime() - t0)
                            val usedHeap = runtime.totalMemory() - runtime.freeMemory()
                            if (usedHeap > peakHeapBytes) peakHeapBytes = usedHeap
                        }
                        val sweepAvg = sweepDurations.average().toLong()
                        val sweepMin = sweepDurations.minOrNull() ?: sweepAvg
                        val sweepMax = sweepDurations.maxOrNull() ?: sweepAvg
                        ScanTraceStore.i(
                            TAG,
                            "Benchmark ${packId.shortBadgeLabel} (${threads}T): load=${warmup.modelLoadMs}ms, " +
                                "avg=${sweepAvg}ms, min=${sweepMin}ms, max=${sweepMax}ms, top=$sweepTop",
                            traceId
                        )
                        threadSweepResults.add(
                            ThreadBenchmarkResult(
                                packId = packId,
                                engineLabel = packId.shortBadgeLabel,
                                numThreads = threads,
                                modelLoadMs = warmup.modelLoadMs,
                                avgMs = sweepAvg,
                                minMs = sweepMin,
                                maxMs = sweepMax,
                                topPrediction = sweepTop
                            )
                        )
                    }
                }
                if (liteRtRunnerOverride == null) {
                    when (scanTarget) {
                        is ActiveOfflineScanTarget.VisionPackReady -> {
                            withContext(visionDispatcher) {
                                visionMutex.withLock {
                                    if (!isClosed) {
                                        ensureInterpreterLocked(scanTarget.pack, activeThreads, traceId)
                                    }
                                }
                            }
                        }
                        else -> releaseVisionClassifier()
                    }
                }
            }

            val avgMs = durationsMs.average().toLong()
            val minMs = durationsMs.minOrNull() ?: avgMs
            val maxMs = durationsMs.maxOrNull() ?: avgMs
            val ramDeltaMb = ((peakHeapBytes - baselineHeapBytes).coerceAtLeast(0L) / (1024f * 1024f))
            val passed = avgMs <= 500L
            val skippedNote = if (missingPacks.isNotEmpty()) {
                "Not installed for thread check: ${missingPacks.joinToString(", ")}"
            } else {
                null
            }

            ScanTraceStore.i(
                TAG,
                "Benchmark complete ($engineLabel): threads=$activeThreads, avg=${avgMs}ms, min=${minMs}ms, " +
                    "max=${maxMs}ms, heapDelta=${"%.1f".format(Locale.US, ramDeltaMb)}MB, passed=$passed",
                traceId
            )

            VisionBenchmarkState.Completed(
                engineLabel = engineLabel,
                avgMs = avgMs,
                minMs = minMs,
                maxMs = maxMs,
                topPrediction = lastTopPrediction,
                ramDeltaMb = ramDeltaMb,
                passedTarget = passed,
                threadSweepResults = threadSweepResults,
                skippedPacksNote = skippedNote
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

    private fun resolveObserverBenchmarkName(mlKit: MlKitScanReport): String =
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

    private fun resolveLiteRtBenchmarkName(
        liteRt: LiteRtScanReport,
        model: OfflineVisionModel
    ): String =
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
                    aiSource = AiEngineSource.fromVisionModel(model)
                ).commonName
            }
            is TaxonomicResolutionResult.LowConfidence -> {
                resolution.bestCandidate?.let {
                    OfflineWildlifeKnowledgeBase.formatDisplayName(it)
                } ?: liteRt.predictions.firstOrNull()?.rawLabel ?: "Wildlife"
            }
        }

    private suspend fun invokeMlKitLabeling(bitmap: Bitmap, traceId: String): MlKitScanReport =
        mlKitRunnerOverride?.label(bitmap, traceId) ?: runMlKitLabeling(bitmap, traceId)

    private suspend fun invokeLiteRtClassifier(
        bitmap: Bitmap,
        readyPack: ReadyVisionPack,
        traceId: String,
        numThreadsOverride: Int? = null
    ): LiteRtScanReport =
        liteRtRunnerOverride?.classify(bitmap, readyPack, traceId)
            ?: runLiteRtClassifier(bitmap, readyPack, traceId, numThreadsOverride)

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
        traceId: String,
        numThreadsOverride: Int? = null
    ): LiteRtScanReport = withContext(visionDispatcher) {
        visionMutex.withLock {
            val startMs = SystemClock.elapsedRealtime()
            val numThreads = (numThreadsOverride ?: numThreadsProvider()).coerceAtLeast(1)
            try {
                val bundle = ensureInterpreterLocked(readyPack, numThreads, traceId)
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
                    val n = readyPack.spec.inputSizePx
                    val pixelCount = n * n
                    val pixelScratch = ensurePixelScratchLocked(pixelCount)
                    val inputBuffer = ensureInputBufferLocked(pixelCount * 3)
                    writeArgbBitmapToRgbByteBuffer(
                        bitmap = prepared.bitmap,
                        pixelScratch = pixelScratch,
                        dest = inputBuffer,
                        inputLut = bundle.inputLut
                    )

                    val outputBuffer = ensureOutputBufferLocked(bundle.outputNumBytes)
                    outputBuffer.clear()

                    val inferStartMs = SystemClock.elapsedRealtime()
                    bundle.interpreter.run(inputBuffer, outputBuffer)
                    val inferenceMs = SystemClock.elapsedRealtime() - inferStartMs

                    outputBuffer.rewind()
                    val outputBytes = ensureOutputBytesLocked(bundle.numClasses)
                    outputBuffer.get(outputBytes, 0, bundle.numClasses)

                    val predictions = extractTopKPredictions(
                        rawBytes = outputBytes,
                        numClasses = bundle.numClasses,
                        scale = bundle.outputScale,
                        zeroPoint = bundle.outputZeroPoint,
                        labels = bundle.labels,
                        k = MAX_RESULTS
                    )

                    val elapsedMs = SystemClock.elapsedRealtime() - startMs
                    val summary = predictions.take(4).joinToString(", ") { pred ->
                        val tag = pred.index?.takeIf { it >= 0 }?.let { "#$it ${pred.rawLabel}" } ?: pred.rawLabel
                        "$tag:${(pred.score * 100).toInt()}%"
                    }.ifBlank { "none" }
                    ScanTraceStore.i(
                        TAG,
                        "${readyPack.spec.shortBadgeLabel} LiteRT: threads=$numThreads, " +
                            "modelLoad=${bundle.modelLoadMs}ms, inference=${inferenceMs}ms, " +
                            "total=${elapsedMs}ms [$summary]",
                        traceId
                    )
                    LiteRtScanReport(
                        packSpec = readyPack.spec,
                        predictions = predictions,
                        summary = summary,
                        elapsedMs = elapsedMs,
                        numThreads = numThreads,
                        modelLoadMs = bundle.modelLoadMs,
                        inferenceMs = inferenceMs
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
                    "${readyPack.spec.shortBadgeLabel} failed after ${elapsedMs}ms (threads=$numThreads)",
                    traceId,
                    t
                )
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = emptyList(),
                    summary = "error:${t.message}",
                    elapsedMs = elapsedMs,
                    error = t,
                    numThreads = numThreads
                )
            }
        }
    }

    private fun ensureInterpreterLocked(
        readyPack: ReadyVisionPack,
        numThreads: Int,
        traceId: String
    ): LoadedInterpreterBundle {
        val current = cachedInterpreter
        val currentInputLut = cachedInputLut
        if (current != null &&
            currentInputLut != null &&
            cachedInterpreterPath == readyPack.modelPath &&
            cachedInterpreterThreads == numThreads
        ) {
            return LoadedInterpreterBundle(
                interpreter = current,
                inputLut = currentInputLut,
                labels = cachedLabels,
                numClasses = cachedNumClasses,
                outputNumBytes = cachedOutputNumBytes,
                outputScale = cachedOutputScale,
                outputZeroPoint = cachedOutputZeroPoint,
                modelLoadMs = 0L
            )
        }
        releaseClassifierLocked()

        val initStartMs = SystemClock.elapsedRealtime()
        val modelFile = File(readyPack.modelPath)
        val labels = if (cachedLabelsPath == readyPack.modelPath && cachedLabels.isNotEmpty()) {
            cachedLabels
        } else {
            loadLabelsFromModelZip(modelFile).also {
                cachedLabels = it
                cachedLabelsPath = readyPack.modelPath
            }
        }

        val mappedBuffer = loadMappedModelBuffer(modelFile)
        val options = Interpreter.Options().apply {
            setNumThreads(numThreads)
        }
        val interpreter = Interpreter(mappedBuffer, options)
        try {
            val n = readyPack.spec.inputSizePx
            val inputTensor = interpreter.getInputTensor(0)
            val inputShape = inputTensor.shape()
            if (inputTensor.dataType() != DataType.UINT8 ||
                inputShape.size != 4 ||
                inputShape[0] != 1 ||
                inputShape[1] != n ||
                inputShape[2] != n ||
                inputShape[3] != 3
            ) {
                throw IllegalStateException(
                    "Unexpected input tensor ${inputTensor.dataType()} ${inputShape.contentToString()} " +
                        "for ${readyPack.spec.shortBadgeLabel} (expected UINT8 [1, $n, $n, 3])"
                )
            }

            val inputQuantParams = inputTensor.quantizationParams()
            val inputLut = buildEfficientNetLiteInputLut(
                scale = inputQuantParams.scale,
                zeroPoint = inputQuantParams.zeroPoint
            )

            val outputTensor = interpreter.getOutputTensor(0)
            val outputShape = outputTensor.shape()
            val numClasses = outputShape.lastOrNull() ?: 0
            if (outputTensor.dataType() != DataType.UINT8 ||
                outputShape.size != 2 ||
                outputShape[0] != 1 ||
                numClasses <= 0
            ) {
                throw IllegalStateException(
                    "Unexpected output tensor ${outputTensor.dataType()} ${outputShape.contentToString()} " +
                        "for ${readyPack.spec.shortBadgeLabel}"
                )
            }
            val quantParams = outputTensor.quantizationParams()
            val outputScale = quantParams.scale
            val outputZeroPoint = quantParams.zeroPoint
            val outputNumBytes = outputTensor.numBytes().coerceAtLeast(numClasses)

            cachedInterpreter = interpreter
            cachedInterpreterPath = readyPack.modelPath
            cachedInterpreterThreads = numThreads
            cachedInputLut = inputLut
            cachedNumClasses = numClasses
            cachedOutputNumBytes = outputNumBytes
            cachedOutputScale = outputScale
            cachedOutputZeroPoint = outputZeroPoint

            val loadMs = SystemClock.elapsedRealtime() - initStartMs
            ScanTraceStore.i(
                TAG,
                "Loaded ${readyPack.spec.shortBadgeLabel} (LiteRT CPU INT8, threads=$numThreads, " +
                    "labels=${labels.size}, scale=$outputScale, zeroPoint=$outputZeroPoint) in ${loadMs}ms",
                traceId
            )
            return LoadedInterpreterBundle(
                interpreter = interpreter,
                inputLut = inputLut,
                labels = labels,
                numClasses = numClasses,
                outputNumBytes = outputNumBytes,
                outputScale = outputScale,
                outputZeroPoint = outputZeroPoint,
                modelLoadMs = loadMs
            )
        } catch (t: Throwable) {
            runCatching { interpreter.close() }
            throw t
        }
    }

    private fun ensurePixelScratchLocked(pixelCount: Int): IntArray {
        val current = reusablePixelScratch
        if (current != null && current.size >= pixelCount) return current
        return IntArray(pixelCount).also { reusablePixelScratch = it }
    }

    private fun ensureInputBufferLocked(numBytes: Int): ByteBuffer {
        val current = reusableInputBuffer
        if (current != null && current.capacity() == numBytes) {
            current.clear()
            return current
        }
        return ByteBuffer.allocateDirect(numBytes)
            .order(ByteOrder.nativeOrder())
            .also { reusableInputBuffer = it }
    }

    private fun ensureOutputBufferLocked(numBytes: Int): ByteBuffer {
        val current = reusableOutputBuffer
        if (current != null && current.capacity() == numBytes) {
            current.clear()
            return current
        }
        return ByteBuffer.allocateDirect(numBytes)
            .order(ByteOrder.nativeOrder())
            .also { reusableOutputBuffer = it }
    }

    private fun ensureOutputBytesLocked(numClasses: Int): ByteArray {
        val current = reusableOutputBytes
        if (current != null && current.size >= numClasses) return current
        return ByteArray(numClasses).also { reusableOutputBytes = it }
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

    suspend fun releaseVisionClassifier(onlyIfPathMatches: String? = null) {
        if (isClosed) return
        if (onlyIfPathMatches != null && cachedInterpreterPath != onlyIfPathMatches) {
            return
        }
        withContext(visionDispatcher) {
            visionMutex.withLock {
                if (onlyIfPathMatches == null || cachedInterpreterPath == onlyIfPathMatches) {
                    releaseClassifierLocked()
                }
            }
        }
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        ScanTraceStore.d(TAG, "Closing WildlifeAiService resources")
        runCatching {
            visionExecutor.execute {
                releaseClassifierLocked()
                reusablePixelScratch = null
                reusableInputBuffer = null
                reusableOutputBuffer = null
                reusableOutputBytes = null
                cachedLabels = emptyList()
                cachedLabelsPath = null
                runCatching { imageLabeler.close() }
            }
        }
        visionExecutor.shutdown()
    }

    private fun releaseClassifierLocked() {
        val interpreter = cachedInterpreter
        cachedInterpreter = null
        cachedInterpreterPath = null
        cachedInterpreterThreads = null
        cachedInputLut = null
        if (interpreter != null) {
            runCatching { interpreter.close() }
        }
    }

    private fun buildSlug(commonName: String): String =
        commonName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "wild_creature" }

    private companion object {
        const val TAG = "WildlifeAiService"
        const val MAX_RESULTS = 20
    }
}
