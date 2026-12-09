package com.example

import android.content.Context
import android.graphics.Bitmap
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
import com.example.data.ai.VisionPackState
import com.example.data.ai.WildlifeAiService
import com.example.data.ai.WildlifeScanResult
import com.example.data.models.AiEngineSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineVisionModelExclusivityTest {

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

    private fun testBitmap(): Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

    @Test
    fun `fresh install defaults to Observer and installed packs do not silently override Observer`() {
        val manager = OfflineVisionPackManager(context)
        assertEquals(OfflineVisionModel.OBSERVER, manager.catalogState.value.activeModel)
        assertTrue(manager.catalogState.value.isActiveModelReady)

        // Even after optional packs are present on disk, Observer remains equipped unless user selects one
        installDummyPackFile(VisionPackId.SCOUT_LITE0)
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        manager.refreshStatus()

        assertEquals(OfflineVisionModel.OBSERVER, manager.catalogState.value.activeModel)
        assertTrue(manager.catalogState.value.packs[VisionPackId.SCOUT_LITE0] is VisionPackState.Ready)
        assertTrue(manager.catalogState.value.packs[VisionPackId.RANGER_LITE2] is VisionPackState.Ready)
    }

    @Test
    fun `switching between Observer, Scout, and Ranger persists and deleting active pack falls back to Observer`() = runBlocking {
        installDummyPackFile(VisionPackId.SCOUT_LITE0)
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        val manager = OfflineVisionPackManager(context)

        assertTrue(manager.setActiveModel(OfflineVisionModel.RANGER_LITE2))
        assertEquals(OfflineVisionModel.RANGER_LITE2, manager.catalogState.value.activeModel)

        // Re-creating manager preserves Ranger selection
        val reloaded = OfflineVisionPackManager(context)
        assertEquals(OfflineVisionModel.RANGER_LITE2, reloaded.catalogState.value.activeModel)

        // User switches back to Observer while both packs stay installed
        assertTrue(reloaded.setActiveModel(OfflineVisionModel.OBSERVER))
        assertEquals(OfflineVisionModel.OBSERVER, reloaded.catalogState.value.activeModel)
        reloaded.refreshStatus()
        assertEquals(OfflineVisionModel.OBSERVER, reloaded.catalogState.value.activeModel)

        // Switch to Ranger, delete Scout (non-active): Ranger stays active
        assertTrue(reloaded.setActiveModel(OfflineVisionModel.RANGER_LITE2))
        reloaded.deletePack(VisionPackId.SCOUT_LITE0)
        repeat(20) {
            if (reloaded.catalogState.value.packs[VisionPackId.SCOUT_LITE0] is VisionPackState.NotInstalled) return@repeat
            delay(25)
        }
        assertEquals(OfflineVisionModel.RANGER_LITE2, reloaded.catalogState.value.activeModel)

        // Delete active Ranger: cleanly switches back to Observer
        reloaded.deletePack(VisionPackId.RANGER_LITE2)
        repeat(20) {
            if (reloaded.catalogState.value.activeModel == OfflineVisionModel.OBSERVER) return@repeat
            delay(25)
        }
        assertEquals(OfflineVisionModel.OBSERVER, reloaded.catalogState.value.activeModel)
    }

    @Test
    fun `cannot equip uninstalled optional pack`() {
        val manager = OfflineVisionPackManager(context)
        assertFalse(manager.setActiveModel(OfflineVisionModel.SCOUT_LITE0))
        assertEquals(OfflineVisionModel.OBSERVER, manager.catalogState.value.activeModel)
    }

    @Test
    fun `when Observer is equipped only ML Kit runs and LiteRT never executes`() = runBlocking {
        installDummyPackFile(VisionPackId.SCOUT_LITE0)
        val manager = OfflineVisionPackManager(context)
        assertEquals(OfflineVisionModel.OBSERVER, manager.catalogState.value.activeModel)

        var mlKitCalls = 0
        var liteRtCalls = 0
        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                mlKitCalls++
                MlKitScanReport(
                    labels = listOf(MlKitLabelPrediction("Cat", 0.99f, index = 118)),
                    summary = "Cat:99%",
                    elapsedMs = 12L
                )
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                LiteRtScanReport(readyPack.spec, emptyList(), "unused", 1L)
            }
        )

        val result = service.identifyAnimal(testBitmap(), "content://test/cat.jpg")
        assertEquals(1, mlKitCalls)
        assertEquals(0, liteRtCalls)
        assertTrue(result is WildlifeScanResult.Identified)
        val entry = (result as WildlifeScanResult.Identified).entry
        assertEquals("Cat", entry.commonName)
        assertEquals(0.99, entry.confidenceScore!!, 0.001)
        assertEquals(AiEngineSource.OBSERVER.storageKey, entry.aiSource)
    }

    @Test
    fun `when Ranger is equipped ML Kit is never invoked even when Ranger scores below 50 percent`() = runBlocking {
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        val manager = OfflineVisionPackManager(context)
        assertTrue(manager.setActiveModel(OfflineVisionModel.RANGER_LITE2))

        var mlKitCalls = 0
        var liteRtCalls = 0
        var invokedPack: VisionPackId? = null
        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                mlKitCalls++
                // Would return 99% Cat if wrongly invoked!
                MlKitScanReport(
                    labels = listOf(MlKitLabelPrediction("Cat", 0.99f, index = 118)),
                    summary = "Cat:99%",
                    elapsedMs = 10L
                )
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                invokedPack = readyPack.spec
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = listOf(LiteRtPrediction("Egyptian cat", 0.39f, index = 285)),
                    summary = "Egyptian cat:39%",
                    elapsedMs = 20L
                )
            }
        )

        val result = service.identifyAnimal(testBitmap(), "content://test/cat.jpg")
        assertEquals(0, mlKitCalls)
        assertEquals(1, liteRtCalls)
        assertEquals(VisionPackId.RANGER_LITE2, invokedPack)
        assertTrue(result is WildlifeScanResult.LowConfidenceOffline)
        val low = result as WildlifeScanResult.LowConfidenceOffline
        assertEquals(0.39f, low.bestConfidenceScore!!, 0.0001f)
        assertEquals(OfflineVisionModel.RANGER_LITE2, low.visionModel)
    }

    @Test
    fun `when Scout is equipped it identifies exclusively without invoking ML Kit or mixing clues`() = runBlocking {
        installDummyPackFile(VisionPackId.SCOUT_LITE0)
        val manager = OfflineVisionPackManager(context)
        assertTrue(manager.setActiveModel(OfflineVisionModel.SCOUT_LITE0))

        var mlKitCalls = 0
        var liteRtCalls = 0
        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                mlKitCalls++
                MlKitScanReport(
                    labels = listOf(MlKitLabelPrediction("Dog", 0.95f, index = 360)),
                    summary = "Dog:95%",
                    elapsedMs = 10L
                )
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = listOf(LiteRtPrediction("kit fox", 0.81f, index = 278)),
                    summary = "Kit Fox:81%",
                    elapsedMs = 15L
                )
            }
        )

        val result = service.identifyAnimal(testBitmap(), "content://test/fox.jpg")
        assertEquals(0, mlKitCalls)
        assertEquals(1, liteRtCalls)
        assertTrue(result is WildlifeScanResult.Identified)
        val entry = (result as WildlifeScanResult.Identified).entry
        assertEquals("Kit Fox", entry.commonName)
        assertEquals(0.81, entry.confidenceScore!!, 0.001)
        assertEquals(AiEngineSource.SCOUT.storageKey, entry.aiSource)
        assertFalse(entry.shortDescription.contains("Dog"))
    }

    @Test
    fun `when Ranger is equipped and succeeds it attributes entry to RANGER`() = runBlocking {
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        val manager = OfflineVisionPackManager(context)
        assertTrue(manager.setActiveModel(OfflineVisionModel.RANGER_LITE2))

        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                MlKitScanReport(listOf(MlKitLabelPrediction("Cat", 0.99f, index = 118)), "Cat:99%", 5L)
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = listOf(LiteRtPrediction("snow leopard", 0.89f, index = 289)),
                    summary = "Snow Leopard:89%",
                    elapsedMs = 18L
                )
            }
        )

        val result = service.identifyAnimal(testBitmap(), "content://test/leopard.jpg")
        assertTrue(result is WildlifeScanResult.Identified)
        val entry = (result as WildlifeScanResult.Identified).entry
        assertEquals("Snow Leopard", entry.commonName)
        assertEquals(0.89, entry.confidenceScore!!, 0.001)
        assertEquals(AiEngineSource.RANGER.storageKey, entry.aiSource)
    }

    @Test
    fun `failing or unavailable optional model returns explicit error and never falls back to ML Kit`() = runBlocking {
        val packFile = installDummyPackFile(VisionPackId.SCOUT_LITE0)
        val manager = OfflineVisionPackManager(context)
        assertTrue(manager.setActiveModel(OfflineVisionModel.SCOUT_LITE0))

        var mlKitCalls = 0
        var liteRtCalls = 0
        val failingService = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                mlKitCalls++
                MlKitScanReport(listOf(MlKitLabelPrediction("Cat", 0.99f, index = 118)), "Cat:99%", 5L)
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                LiteRtScanReport(
                    packSpec = readyPack.spec,
                    predictions = emptyList(),
                    summary = "error:corrupt",
                    elapsedMs = 5L,
                    error = IllegalStateException("Corrupt model")
                )
            }
        )

        val errorResult = failingService.identifyAnimal(testBitmap(), "content://test/a.jpg")
        assertEquals(0, mlKitCalls)
        assertEquals(1, liteRtCalls)
        assertTrue(errorResult is WildlifeScanResult.Error)
        assertEquals("Scout Vision Scan Failed", (errorResult as WildlifeScanResult.Error).title)

        // Now delete the model file behind the scenes to simulate unavailable file
        packFile.delete()
        val missingResult = failingService.identifyAnimal(testBitmap(), "content://test/a.jpg")
        assertEquals(0, mlKitCalls)
        assertEquals(1, liteRtCalls)
        assertTrue(missingResult is WildlifeScanResult.Error)
        assertEquals("Scout Vision Not Ready", (missingResult as WildlifeScanResult.Error).title)
    }

    @Test
    fun `benchmark executes only the equipped model and labels result accurately`() = runBlocking {
        installDummyPackFile(VisionPackId.RANGER_LITE2)
        val manager = OfflineVisionPackManager(context)

        var mlKitCalls = 0
        var liteRtCalls = 0
        val service = WildlifeAiService(
            context = context,
            visionPackManager = manager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                mlKitCalls++
                MlKitScanReport(listOf(MlKitLabelPrediction("Dog", 0.91f, index = 360)), "Dog:91%", 8L)
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, readyPack, _ ->
                liteRtCalls++
                LiteRtScanReport(readyPack.spec, listOf(LiteRtPrediction("red fox", 0.88f, index = 277)), "Red Fox:88%", 9L)
            }
        )

        val observerBench = service.runVisionBenchmark(testBitmap())
        assertTrue(observerBench is VisionBenchmarkState.Completed)
        assertEquals("Observer", (observerBench as VisionBenchmarkState.Completed).engineLabel)
        assertEquals(6, mlKitCalls)
        assertEquals(0, liteRtCalls)

        mlKitCalls = 0
        liteRtCalls = 0
        assertTrue(manager.setActiveModel(OfflineVisionModel.RANGER_LITE2))
        val rangerBench = service.runVisionBenchmark(testBitmap())
        assertTrue(rangerBench is VisionBenchmarkState.Completed)
        assertEquals("Ranger Vision", (rangerBench as VisionBenchmarkState.Completed).engineLabel)
        assertEquals(0, mlKitCalls)
        assertEquals(6, liteRtCalls)
    }
}
