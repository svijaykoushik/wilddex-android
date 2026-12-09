package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StarterSpecies
import com.example.data.ai.LiteRtClassifierRunner
import com.example.data.ai.LiteRtPrediction
import com.example.data.ai.LiteRtScanReport
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.ai.WildlifeAiService
import com.example.data.ai.WildlifeScanResult
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.models.AiEngineSource
import com.example.data.repository.WildDexRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthBoundaryAndOnboardingTest {

    private lateinit var mainDispatcher: ExecutorCoroutineDispatcher
    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var prefsFile: File
    private lateinit var prefsScope: CoroutineScope
    private lateinit var database: WildDexDatabase
    private lateinit var localPrefsStore: LocalPreferencesStore
    private lateinit var packManager: OfflineVisionPackManager
    private lateinit var repository: WildDexRepository
    private lateinit var aiService: WildlifeAiService
    private lateinit var viewModel: WildDexViewModel

    @Before
    fun setUp() {
        mainDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(mainDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("wilddex_vision_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "vision_packs").deleteRecursively()

        val id = System.nanoTime()
        dbFile = File(context.filesDir, "auth_boundary_$id.db")
        prefsFile = File(context.filesDir, "auth_boundary_prefs_$id.preferences_pb")
        prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        database = Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        localPrefsStore = LocalPreferencesStore(
            PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile })
        )
        repository = WildDexRepository(
            localSightingsStore = LocalSightingsStore(database),
            localPreferencesStore = localPrefsStore
        )
        packManager = OfflineVisionPackManager(context)
        aiService = WildlifeAiService(
            context = context,
            visionPackManager = packManager,
            liteRtRunnerOverride = LiteRtClassifierRunner { _, pack, _ ->
                LiteRtScanReport(
                    packSpec = pack.spec,
                    predictions = listOf(
                        LiteRtPrediction(
                            rawLabel = "red fox",
                            score = 0.89f,
                            index = 277
                        )
                    ),
                    summary = "mocked ${pack.spec.shortBadgeLabel}",
                    elapsedMs = 12L
                )
            }
        )
        viewModel = WildDexViewModel(
            repository = repository,
            aiService = aiService,
            visionPackManager = packManager,
            initialUserId = null
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        if (::prefsScope.isInitialized) prefsScope.cancel()
        dbFile.delete()
        prefsFile.delete()
        File(context.filesDir, "vision_packs").deleteRecursively()
        Dispatchers.resetMain()
        if (::mainDispatcher.isInitialized) mainDispatcher.close()
    }

    private fun installDummyPack(spec: VisionPackId) {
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
        packManager.refreshStatus()
    }

    @Test
    fun `scout and ranger downloads are blocked when unauthenticated while downloaded packs run offline without auth`() = runBlocking {
        // Unauthenticated download request via manager is refused
        assertFalse(packManager.startDownload(VisionPackId.SCOUT_LITE0, isAuthenticated = false))
        assertTrue(packManager.catalogState.value.packs[VisionPackId.SCOUT_LITE0] is VisionPackState.NotInstalled)

        // Unauthenticated download request via ViewModel emits contextual sign-in prompt
        viewModel.startVisionPackDownload(VisionPackId.RANGER_LITE2)
        val prompt = viewModel.authPromptRequest.value
        assertEquals(AuthPromptRequest.VisionPackDownload(VisionPackId.RANGER_LITE2), prompt)

        viewModel.dismissAuthPrompt()
        assertNull(viewModel.authPromptRequest.value)

        // Already-downloaded Scout pack remains equippable and usable offline while signed out
        installDummyPack(VisionPackId.SCOUT_LITE0)
        viewModel.selectActiveVisionModel(OfflineVisionModel.SCOUT_LITE0)
        assertEquals(OfflineVisionModel.SCOUT_LITE0, viewModel.visionCatalogState.value.activeModel)
        assertNull(viewModel.activeUserId.value)

        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val scanResult = aiService.identifyAnimal(bitmap, "file:///tmp/fox.jpg")
        bitmap.recycle()
        assertTrue(scanResult is WildlifeScanResult.Identified)
        assertEquals(
            AiEngineSource.SCOUT.storageKey,
            (scanResult as WildlifeScanResult.Identified).entry.aiSource
        )
    }

    @Test
    fun `post-first-sighting sign-in prompt triggers once for guest and stays suppressed afterward`() = runBlocking {
        val collector = launch { viewModel.creaturesState.collect() }

        val firstSample = StarterSpecies.samples.first()
        val firstCatchDone = CompletableDeferred<String>()
        viewModel.catchCreature(firstSample) { firstCatchDone.complete(it) }
        withTimeout(5_000L) { firstCatchDone.await() }

        val prompt = withTimeout(5_000L) {
            viewModel.authPromptRequest.first { it != null }
        }
        assertEquals(AuthPromptRequest.FirstSightingBackup(firstSample.commonName), prompt)
        assertTrue(localPrefsStore.onboardingStateFlow.first().hasShownPostFirstCatchPrompt)

        viewModel.dismissAuthPrompt()
        assertNull(viewModel.authPromptRequest.value)

        // Catching a second sighting while signed out must NOT prompt again
        val secondSample = StarterSpecies.samples.last()
        val secondCatchDone = CompletableDeferred<String>()
        viewModel.catchCreature(secondSample) { secondCatchDone.complete(it) }
        withTimeout(5_000L) { secondCatchDone.await() }
        assertNull(viewModel.authPromptRequest.value)

        collector.cancel()
    }

    @Test
    fun `already signed-in catch does not emit guest backup prompt`() = runBlocking {
        viewModel.onAuthUserChanged("alice_uid")

        val sample = StarterSpecies.samples.first()
        val catchDone = CompletableDeferred<String>()
        viewModel.catchCreature(sample) { catchDone.complete(it) }
        withTimeout(5_000L) { catchDone.await() }

        assertNull(viewModel.authPromptRequest.value)
        assertFalse(localPrefsStore.onboardingStateFlow.first().hasShownPostFirstCatchPrompt)
    }
}
