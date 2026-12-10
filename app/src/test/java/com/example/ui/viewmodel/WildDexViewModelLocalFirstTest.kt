package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.MlKitLabelPrediction
import com.example.data.ai.MlKitLabelRunner
import com.example.data.ai.MlKitScanReport
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.WildlifeAiService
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WildDexViewModelLocalFirstTest {

    private lateinit var mainDispatcher: ExecutorCoroutineDispatcher
    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var prefsFile: File
    private lateinit var photoFile: File
    private lateinit var prefsScope: CoroutineScope
    private lateinit var database: WildDexDatabase
    private lateinit var localPrefsStore: LocalPreferencesStore
    private lateinit var repository: WildDexRepository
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
        dbFile = File(context.filesDir, "vm_test_$id.db")
        prefsFile = File(context.filesDir, "vm_prefs_$id.preferences_pb")
        photoFile = File(context.cacheDir, "input_fox_$id.jpg")

        val sampleBitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        FileOutputStream(photoFile).use { out ->
            sampleBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        sampleBitmap.recycle()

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
        val packManager = OfflineVisionPackManager(context)
        val aiService = WildlifeAiService(
            context = context,
            visionPackManager = packManager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                MlKitScanReport(
                    labels = listOf(MlKitLabelPrediction(text = "Dog", confidence = 0.92f, index = 360)),
                    summary = "mocked observer match",
                    elapsedMs = 15L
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
        photoFile.delete()
        File(context.filesDir, "captured_photos").deleteRecursively()
        Dispatchers.resetMain()
        if (::mainDispatcher.isInitialized) mainDispatcher.close()
    }

    @Test
    fun `observer scan and manual catch work unauthenticated and dismiss tips locally`() = runBlocking {
        val collector = launch { viewModel.creaturesState.collect() }
        val prefsCollector = launch { viewModel.shortcutPrefs.collect() }

        val initialState = withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success }
        } as UiState.Success
        assertTrue(initialState.data.isEmpty())
        assertNull(viewModel.activeUserId.value)

        val openedDeferred = CompletableDeferred<String>()
        viewModel.scanPhoto(context, Uri.fromFile(photoFile)) { routeId ->
            openedDeferred.complete(routeId)
        }

        val openedId = withTimeout(10_000L) { openedDeferred.await() }
        val pending = viewModel.pendingDiscovery.value!!
        assertEquals(WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID, openedId)
        assertEquals("Domestic Dog", pending.commonName)
        assertEquals(AiEngineSource.OBSERVER.storageKey, pending.aiSource)
        assertTrue(pending.photoUri?.startsWith("file:") == true)
        assertNull(pending.photoData)

        // Tips dismissed locally without requiring sign-in
        val updatedPrefs = withTimeout(5_000L) {
            viewModel.shortcutPrefs.first { !it.showScannerTips }
        }
        assertFalse(updatedPrefs.showScannerTips)

        // Catch discovery locally as guest
        val caughtDeferred = CompletableDeferred<String>()
        viewModel.catchCreature(pending) { savedId -> caughtDeferred.complete(savedId) }
        val caughtId = withTimeout(5_000L) { caughtDeferred.await() }
        val afterCatch = withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success && it.data.isNotEmpty() }
        } as UiState.Success
        assertEquals(1, afterCatch.data.size)
        assertEquals(caughtId, afterCatch.data.first().id)

        collector.cancel()
        prefsCollector.cancel()
    }

    @Test
    fun `autoSaveScans saves observer sightings locally when unauthenticated`() = runBlocking {
        val collector = launch { viewModel.creaturesState.collect() }
        val prefsCollector = launch { viewModel.shortcutPrefs.collect() }

        // Ensure DataStore & Room initial collectors are active before mutating prefs
        withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success }
        }
        viewModel.updateShortcutPreferences(
            pinnedKeys = viewModel.shortcutPrefs.value.pinnedShortcuts,
            showScannerTips = true,
            autoSaveScans = true
        )
        withTimeout(5_000L) {
            viewModel.shortcutPrefs.first { it.autoSaveScans }
        }

        val navigatedDeferred = CompletableDeferred<String>()
        var immediateResolvedFromState: String? = null
        var immediateStateHasSaved = false
        viewModel.scanPhoto(context, Uri.fromFile(photoFile)) { routeId ->
            immediateResolvedFromState = viewModel.findCreatureForDetails(routeId)?.commonName
            immediateStateHasSaved = (viewModel.creaturesState.value as? UiState.Success)
                ?.data
                ?.any { it.id == routeId } == true
            navigatedDeferred.complete(routeId)
        }

        val navigatedId = withTimeout(10_000L) { navigatedDeferred.await() }
        assertTrue("creaturesState must contain $navigatedId before opening Details", immediateStateHasSaved)
        assertEquals("Domestic Dog", immediateResolvedFromState)
        val afterAutoSave = withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success && it.data.isNotEmpty() }
        } as UiState.Success
        assertNotNull(navigatedId)
        assertFalse(navigatedId == WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID)
        assertEquals(navigatedId, afterAutoSave.data.first().id)
        assertNull(viewModel.pendingDiscovery.value)

        collector.cancel()
        prefsCollector.cancel()
    }

    @Test
    fun `manual catch resolves newly saved creature immediately at navigation callback before Room Flow catches up`() = runBlocking {
        val collector = launch { viewModel.creaturesState.collect() }
        withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success }
        }

        viewModel.trySampleCreature { }
        val pending = viewModel.pendingDiscovery.value!!

        val caughtDeferred = CompletableDeferred<String>()
        var immediateStateHasSaved = false
        var immediateFoundName: String? = null
        viewModel.catchCreature(pending) { savedId ->
            immediateFoundName = viewModel.findCreatureForDetails(savedId)?.commonName
            immediateStateHasSaved = (viewModel.creaturesState.value as? UiState.Success)
                ?.data
                ?.any { it.id == savedId } == true
            caughtDeferred.complete(savedId)
        }

        val savedId = withTimeout(5_000L) { caughtDeferred.await() }
        assertTrue("creaturesState must already contain $savedId when catchCreature opens Details", immediateStateHasSaved)
        assertEquals(pending.commonName, immediateFoundName)
        assertNotNull(viewModel.ensureCreatureForDetails(savedId))
        collector.cancel()
    }

    @Test
    fun `auth state transition clears account sightings and blocks cross-session undo`() = runBlocking {
        val collector = launch { viewModel.creaturesState.collect() }

        viewModel.onAuthUserChanged("alice_uid")
        assertEquals("alice_uid", viewModel.activeUserId.value)

        val caughtDeferred = CompletableDeferred<String>()
        viewModel.trySampleCreature { }
        val sample = viewModel.pendingDiscovery.value!!
        viewModel.catchCreature(sample) { caughtDeferred.complete(it) }
        val aliceCreatureId = withTimeout(5_000L) { caughtDeferred.await() }

        val aliceState = withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success && it.data.isNotEmpty() }
        } as UiState.Success
        val aliceEntry = aliceState.data.first { it.id == aliceCreatureId }

        val releasedDeferred = CompletableDeferred<Boolean>()
        viewModel.releaseCreature(aliceEntry) { releasedDeferred.complete(true) }
        assertTrue(withTimeout(5_000L) { releasedDeferred.await() })
        withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success && it.data.isEmpty() }
        }

        // Sign out before tapping Undo; undo must NOT restore Alice's item into Guest
        viewModel.onAuthUserChanged(null)
        assertNull(viewModel.activeUserId.value)
        viewModel.undoRelease()

        val guestAfterSignOut = withTimeout(5_000L) {
            viewModel.creaturesState.first { it is UiState.Success }
        } as UiState.Success
        assertTrue(guestAfterSignOut.data.isEmpty())

        // Observer remains active without auth
        assertEquals(OfflineVisionModel.OBSERVER, viewModel.visionCatalogState.value.activeModel)

        collector.cancel()
    }
}
