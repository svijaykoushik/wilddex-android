package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.LiteRtClassifierRunner
import com.example.data.ai.LiteRtPrediction
import com.example.data.ai.LiteRtScanReport
import com.example.data.ai.MlKitLabelPrediction
import com.example.data.ai.MlKitLabelRunner
import com.example.data.ai.MlKitScanReport
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.VisionBenchmarkState
import com.example.data.ai.VisionPackId
import com.example.data.ai.WildlifeAiService
import com.example.data.ai.WildlifeScanResult
import com.example.data.ai.buildEfficientNetLiteInputLut
import com.example.data.ai.defaultLiteRtNumThreads
import com.example.data.ai.dequantizeUint8Score
import com.example.data.ai.extractTopKPredictions
import com.example.data.ai.loadLabelsFromModelZip
import com.example.data.ai.writeArgbBitmapToRgbByteBuffer
import com.example.data.classification.ClassificationIndex
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.repository.WildDexRepository
import com.example.ui.viewmodel.WildDexViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiteRtInferenceAndPreloadTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("wilddex_vision_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "vision_packs").deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.filesDir, "vision_packs").deleteRecursively()
    }

    private fun installDummyPackFile(spec: VisionPackId): File {
        val dir = File(context.filesDir, "vision_packs").apply { mkdirs() }
        val file = File(dir, spec.fileName)
        file.outputStream().use { out ->
            val chunk = ByteArray(64 * 1024)
            var written = 0L
            while (written < spec.minValidBytes) {
                out.write(chunk)
                written += chunk.size
            }
        }
        return file
    }

    @Test
    fun `defaultLiteRtNumThreads clamps half of core count between 1 and 4`() {
        assertEquals(1, defaultLiteRtNumThreads(1))
        assertEquals(1, defaultLiteRtNumThreads(2))
        assertEquals(1, defaultLiteRtNumThreads(3))
        assertEquals(2, defaultLiteRtNumThreads(4))
        assertEquals(3, defaultLiteRtNumThreads(6))
        assertEquals(4, defaultLiteRtNumThreads(8))   // Redmi 9 Power (Snapdragon 662)
        assertEquals(4, defaultLiteRtNumThreads(16))
    }

    @Test
    fun `dequantizeUint8Score handles unsigned bytes and tensor scale and zeroPoint`() {
        val scale = 1f / 256f
        assertEquals(0f, dequantizeUint8Score(0.toByte(), scale, 0), 1e-6f)
        assertEquals(128f / 256f, dequantizeUint8Score(128.toByte(), scale, 0), 1e-6f)
        assertEquals(255f / 256f, dequantizeUint8Score(255.toByte(), scale, 0), 1e-6f)
        assertEquals(0.25f, dequantizeUint8Score(148.toByte(), 0.01f, 123), 1e-6f)
    }

    @Test
    fun `extractTopKPredictions returns top 5 descending with exact index and label`() {
        val labels = List(1000) { idx ->
            when (idx) {
                277 -> "red fox"
                278 -> "kit fox"
                279 -> "Arctic fox"
                280 -> "grey fox"
                285 -> "Egyptian cat"
                else -> "class_$idx"
            }
        }
        val raw = ByteArray(1000)
        raw[277] = 230.toByte() // 230/256
        raw[278] = 180.toByte() // 180/256
        raw[285] = 140.toByte() // 140/256
        raw[279] = 90.toByte()  // 90/256
        raw[280] = 40.toByte()  // 40/256
        raw[10] = 15.toByte()

        val top5 = extractTopKPredictions(
            rawBytes = raw,
            numClasses = 1000,
            scale = 1f / 256f,
            zeroPoint = 0,
            labels = labels,
            k = 5
        )

        assertEquals(5, top5.size)
        assertEquals(listOf(277, 278, 285, 279, 280), top5.map { it.index })
        assertEquals(listOf("red fox", "kit fox", "Egyptian cat", "Arctic fox", "grey fox"), top5.map { it.rawLabel })
        assertEquals(230f / 256f, top5[0].score, 1e-6f)
        assertEquals(40f / 256f, top5[4].score, 1e-6f)
    }

    @Test
    fun `extractTopKPredictions with k=20 retains animal predictions ranked below top-5 excluded classes`() {
        val labels = List(1000) { idx ->
            when (idx) {
                277 -> "red fox"
                else -> "class_$idx"
            }
        }
        val raw = ByteArray(1000)
        // Top-5 slots occupied by excluded/non-animal indices 500..504
        raw[500] = 90.toByte()
        raw[501] = 80.toByte()
        raw[502] = 70.toByte()
        raw[503] = 60.toByte()
        raw[504] = 50.toByte()
        // Active animal at rank #6
        raw[277] = 40.toByte()

        val top20 = extractTopKPredictions(
            rawBytes = raw,
            numClasses = 1000,
            scale = 1f / 256f,
            zeroPoint = 0,
            labels = labels,
            k = 20
        )

        assertEquals(20, top20.size)
        assertEquals(277, top20[5].index)
        assertEquals("red fox", top20[5].rawLabel)
        assertEquals(40f / 256f, top20[5].score, 1e-6f)
    }

    @Test
    fun `buildEfficientNetLiteInputLut quantizes normalized values for Scout and Ranger parameters`() {
        // channel value to expected byte, worked out as round(((p - 127) / 128) / scale + zeroPoint)
        val scout = buildEfficientNetLiteInputLut(scale = 0.012566f, zeroPoint = 131)
        val ranger = buildEfficientNetLiteInputLut(scale = 0.012343f, zeroPoint = 125)
        val channelValues = intArrayOf(0, 1, 64, 126, 127, 128, 192, 254, 255)
        val expectedScout = intArrayOf(52, 53, 92, 130, 131, 132, 171, 210, 211)
        val expectedRanger = intArrayOf(45, 45, 85, 124, 125, 126, 166, 205, 206)

        assertEquals(256, scout.size)
        assertEquals(256, ranger.size)
        channelValues.forEachIndexed { i, p ->
            assertEquals("Scout p=$p", expectedScout[i], scout[p].toInt() and 0xFF)
            assertEquals("Ranger p=$p", expectedRanger[i], ranger[p].toInt() and 0xFF)
        }
    }

    @Test
    fun `buildEfficientNetLiteInputLut clamps to the uint8 range`() {
        val lut = buildEfficientNetLiteInputLut(scale = 0.001f, zeroPoint = 128)
        assertEquals(0, lut[0].toInt() and 0xFF)
        assertEquals(128, lut[127].toInt() and 0xFF)
        assertEquals(255, lut[255].toInt() and 0xFF)
    }

    @Test
    fun `writeArgbBitmapToRgbByteBuffer packs RGB bytes mapped through the input lookup table`() {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.rgb(255, 10, 20))
            setPixel(1, 0, Color.rgb(0, 128, 254))
            setPixel(0, 1, Color.rgb(12, 34, 56))
            setPixel(1, 1, Color.rgb(200, 201, 202))
        }
        val scratch = IntArray(4)
        val buffer = ByteBuffer.allocateDirect(4 * 3).order(ByteOrder.nativeOrder())

        // Inverting table: shows every channel goes through the lookup, in R, G, B order
        val inputLut = ByteArray(256) { p -> (255 - p).toByte() }

        writeArgbBitmapToRgbByteBuffer(bitmap, scratch, buffer, inputLut)

        assertEquals(0, buffer.position())
        assertEquals(12, buffer.remaining())
        val expected = intArrayOf(
            255, 10, 20,
            0, 128, 254,
            12, 34, 56,
            200, 201, 202
        )
        for (value in expected) {
            assertEquals(255 - value, buffer.get().toInt() and 0xFF)
        }
        bitmap.recycle()
    }

    @Test
    fun `loadLabelsFromModelZip reads labels_without_background after non-zip prefix bytes without shifting label positions`() {
        val tempFile = File(context.cacheDir, "mock_model_${System.nanoTime()}.tflite")
        try {
            val zipBytes = ByteArrayOutputStream().use { baos ->
                ZipOutputStream(baos).use { zos ->
                    zos.putNextEntry(ZipEntry("metadata.json"))
                    zos.write("{}".toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("labels_without_background.txt"))
                    // Include an interior blank line to verify positions are preserved (index 2 stays "red fox")
                    zos.write("tench\n\nred fox\nEgyptian cat\n".toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                baos.toByteArray()
            }
            FileOutputStream(tempFile).use { fos ->
                // Simulate non-zip TFLite FlatBuffer prefix bytes before the embedded ZIP archive
                fos.write(byteArrayOf(0x1C, 0x00, 0x00, 0x00, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()))
                fos.write(ByteArray(256) { idx -> ((idx * 31 + 7) and 0xFF).toByte() })
                fos.write(zipBytes)
            }

            val labels = loadLabelsFromModelZip(tempFile)
            assertEquals(listOf("tench", "", "red fox", "Egyptian cat"), labels)
            assertEquals("red fox", labels[2])
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `loadLabelsFromModelZip fails with clear error when zip header or labels file is missing`() {
        val noZipFile = File(context.cacheDir, "no_zip_${System.nanoTime()}.tflite")
        val missingLabelsFile = File(context.cacheDir, "missing_labels_${System.nanoTime()}.tflite")
        try {
            noZipFile.writeBytes(byteArrayOf(0x1C, 0x00, 0x00, 0x00, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()))
            val noZipError = runCatching { loadLabelsFromModelZip(noZipFile) }.exceptionOrNull()
            assertTrue(noZipError is IllegalStateException)
            assertTrue(noZipError?.message?.contains("50 4B 03 04") == true)

            val zipWithoutLabels = ByteArrayOutputStream().use { baos ->
                ZipOutputStream(baos).use { zos ->
                    zos.putNextEntry(ZipEntry("other.txt"))
                    zos.write("hello\n".toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                baos.toByteArray()
            }
            FileOutputStream(missingLabelsFile).use { fos ->
                fos.write(byteArrayOf(0x1C, 0x00, 0x00, 0x00, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()))
                fos.write(zipWithoutLabels)
            }
            val missingEntryError = runCatching { loadLabelsFromModelZip(missingLabelsFile) }.exceptionOrNull()
            assertTrue(missingEntryError is IllegalStateException)
            assertTrue(missingEntryError?.message?.contains("labels_without_background.txt") == true)
        } finally {
            noZipFile.delete()
            missingLabelsFile.delete()
        }
    }

    @Test
    fun `extended benchmark sweeps Scout and Ranger across 1, 2 and 4 threads when installed`() = runBlocking {
        installDummyPackFile(VisionPackId.SCOUT_LITE0)
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        val manager = OfflineVisionPackManager(context)
        assertTrue(manager.setActiveModel(OfflineVisionModel.SCOUT_LITE0))

        var liteRtCalls = 0
        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = listOf(LiteRtPrediction("red fox", 0.90f, index = 277)),
                    summary = "red fox:90%",
                    elapsedMs = 10L
                )
            },
            numThreadsProvider = { 4 }
        )

        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val result = service.runVisionBenchmark(
            sampleBitmap = bitmap,
            threadCounts = listOf(1, 2, 4),
            includeAllInstalledPacks = true
        )
        bitmap.recycle()
        service.close()

        assertTrue(result is VisionBenchmarkState.Completed)
        val completed = result as VisionBenchmarkState.Completed
        assertEquals("Scout Vision", completed.engineLabel)
        assertEquals(6, completed.threadSweepResults.size)
        assertEquals(
            listOf(
                VisionPackId.SCOUT_LITE0 to 1,
                VisionPackId.SCOUT_LITE0 to 2,
                VisionPackId.SCOUT_LITE0 to 4,
                VisionPackId.RANGER_LITE2 to 1,
                VisionPackId.RANGER_LITE2 to 2,
                VisionPackId.RANGER_LITE2 to 4
            ),
            completed.threadSweepResults.map { it.packId to it.numThreads }
        )
        // 6 runs for primary equipped model + 6 configs * 6 runs = 42
        assertEquals(42, liteRtCalls)
    }

    @Test
    fun `preloadOfflineResources and offline scan work concurrently without artificial 1250ms wait`() = runBlocking {
        val mainDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(mainDispatcher)
        val id = System.nanoTime()
        val dbFile = File(context.filesDir, "preload_test_$id.db")
        val prefsFile = File(context.filesDir, "preload_prefs_$id.preferences_pb")
        val photoFile = File(context.cacheDir, "preload_photo_$id.jpg")
        val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val database = Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        var service: WildlifeAiService? = null
        try {
            val bmp = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
            FileOutputStream(photoFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()

            val manager = OfflineVisionPackManager(context)
            service = WildlifeAiService(
                context = context,
                visionPackManager = manager,
                mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                    MlKitScanReport(
                        labels = listOf(MlKitLabelPrediction("Dog", 0.92f, index = 360)),
                        summary = "Dog:92%",
                        elapsedMs = 5L
                    )
                }
            )
            val repository = WildDexRepository(
                localSightingsStore = LocalSightingsStore(database),
                localPreferencesStore = LocalPreferencesStore(
                    PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile })
                )
            )
            val vm = WildDexViewModel(
                repository = repository,
                aiService = service,
                visionPackManager = manager,
                initialUserId = null
            )

            val preloadJob = launch(Dispatchers.IO) {
                service.preloadOfflineResources()
            }
            val startMs = SystemClock.elapsedRealtime()
            val opened = CompletableDeferred<String>()
            vm.scanPhoto(context, Uri.fromFile(photoFile)) { opened.complete(it) }
            val route = withTimeout(5_000L) { opened.await() }
            val elapsedMs = SystemClock.elapsedRealtime() - startMs
            preloadJob.join()

            assertEquals(WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID, route)
            assertTrue("Expected offline scan without 1250ms delay, took ${elapsedMs}ms", elapsedMs < 1200L)
            assertEquals("Domestic Dog", vm.pendingDiscovery.value?.commonName)
            // Verify singleton ClassificationIndex is initialized and reusable
            assertTrue(ClassificationIndex.getInstance(context).nodesById.isNotEmpty())
        } finally {
            service?.close()
            database.close()
            prefsScope.cancel()
            dbFile.delete()
            prefsFile.delete()
            photoFile.delete()
            File(context.filesDir, "captured_photos").deleteRecursively()
            Dispatchers.resetMain()
            mainDispatcher.close()
        }
    }
}
