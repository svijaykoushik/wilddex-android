package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StarterSpecies
import com.example.data.ai.LiteRtClassifierRunner
import com.example.data.ai.LiteRtPrediction
import com.example.data.ai.LiteRtScanReport
import com.example.data.ai.MlKitLabelPrediction
import com.example.data.ai.MlKitLabelRunner
import com.example.data.ai.MlKitScanReport
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.ai.WildlifeAiService
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingEntity
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.ShortcutAction
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.data.repository.WildDexRepository
import com.example.data.sync.CloudSyncGateway
import com.example.data.sync.SyncPushException
import com.example.data.sync.SyncPushFailureKind
import com.example.data.sync.SyncStatus
import com.example.ui.viewmodel.AuthPromptRequest
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WildDexViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalFirstEndToEndCujTest {

    private lateinit var mainDispatcher: ExecutorCoroutineDispatcher
    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var prefsFile: File
    private lateinit var samplePhotoFile: File

    private val activeScopes = mutableListOf<CoroutineScope>()
    private val openDatabases = mutableListOf<WildDexDatabase>()
    private val activeViewModels = mutableListOf<WildDexViewModel>()
    private lateinit var packManager: OfflineVisionPackManager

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
        File(context.filesDir, "captured_photos").deleteRecursively()

        val id = System.nanoTime()
        dbFile = File(context.filesDir, "e2e_wilddex_$id.db")
        prefsFile = File(context.filesDir, "e2e_prefs_$id.preferences_pb")
        samplePhotoFile = File(context.cacheDir, "e2e_scan_$id.jpg")

        val bitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(190, 95, 45))
        }
        FileOutputStream(samplePhotoFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bitmap.recycle()

        packManager = OfflineVisionPackManager(context)
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { vm ->
            runCatching {
                val method = vm.javaClass.getDeclaredMethod("onCleared")
                method.isAccessible = true
                method.invoke(vm)
            }
        }
        activeViewModels.clear()
        openDatabases.forEach { if (it.isOpen) it.close() }
        openDatabases.clear()
        activeScopes.forEach { it.cancel() }
        activeScopes.clear()

        dbFile.delete()
        prefsFile.delete()
        samplePhotoFile.delete()
        File(context.filesDir, "vision_packs").deleteRecursively()
        File(context.filesDir, "captured_photos").deleteRecursively()
        Dispatchers.resetMain()
        if (::mainDispatcher.isInitialized) mainDispatcher.close()
    }

    private fun buildAppStack(
        cloudGateway: CloudSyncGateway,
        initialUserId: String?,
        mlKitLabel: String = "Dog",
        mlKitIndex: Int = 360,
        liteRtLabel: String = "great grey owl",
        liteRtIndex: Int = 24
    ): AppStack {
        val db = Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        openDatabases.add(db)

        val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        activeScopes.add(prefsScope)
        activeScopes.add(syncScope)

        val prefsStore = LocalPreferencesStore(
            PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile })
        )
        val sightingsStore = LocalSightingsStore(db)
        val repository = WildDexRepository(
            localSightingsStore = sightingsStore,
            localPreferencesStore = prefsStore,
            cloudGateway = cloudGateway,
            appContext = context,
            syncScope = syncScope
        )
        val aiService = WildlifeAiService(
            context = context,
            visionPackManager = packManager,
            mlKitRunnerOverride = MlKitLabelRunner { _, _ ->
                MlKitScanReport(
                    labels = listOf(MlKitLabelPrediction(text = mlKitLabel, confidence = 0.91f, index = mlKitIndex)),
                    summary = "observer $mlKitLabel",
                    elapsedMs = 10L
                )
            },
            liteRtRunnerOverride = LiteRtClassifierRunner { _, pack, _ ->
                LiteRtScanReport(
                    packSpec = pack.spec,
                    predictions = listOf(
                        LiteRtPrediction(
                            rawLabel = liteRtLabel,
                            score = 0.88f,
                            index = liteRtIndex
                        )
                    ),
                    summary = "litert $liteRtLabel",
                    elapsedMs = 12L
                )
            }
        )
        val viewModel = WildDexViewModel(
            repository = repository,
            aiService = aiService,
            visionPackManager = packManager,
            initialUserId = initialUserId
        )
        activeViewModels.add(viewModel)
        return AppStack(db, prefsScope, syncScope, repository, viewModel)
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
    fun `cuj1 unauthenticated launch scan catch prompt restart and offline retry sync`() = runBlocking {
        val gateway = FaultInjectingCloudGateway()
        val stack1 = buildAppStack(cloudGateway = gateway, initialUserId = null)
        val vm1 = stack1.viewModel

        val collector1 = launch { vm1.creaturesState.collect() }
        val prefsCollector1 = launch { vm1.shortcutPrefs.collect() }
        withTimeout(5_000L) {
            vm1.creaturesState.first { it is UiState.Success && it.data.isEmpty() }
        }
        assertNull(vm1.activeUserId.value)
        assertEquals(OfflineVisionModel.OBSERVER, vm1.visionCatalogState.value.activeModel)

        // 1. Scan photo unauthenticated via Observer & manually catch
        val scanRouteDeferred = CompletableDeferred<String>()
        vm1.scanPhoto(context, Uri.fromFile(samplePhotoFile)) { scanRouteDeferred.complete(it) }
        val routeId = withTimeout(10_000L) { scanRouteDeferred.await() }
        assertEquals(WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID, routeId)

        val discovered = vm1.pendingDiscovery.value!!
        assertEquals("Domestic Dog", discovered.commonName)
        val firstCatchIdDeferred = CompletableDeferred<String>()
        vm1.catchCreature(discovered) { firstCatchIdDeferred.complete(it) }
        val firstCatchId = withTimeout(5_000L) { firstCatchIdDeferred.await() }

        // 2. First sighting triggers sign-in backup prompt once
        val prompt = withTimeout(5_000L) { vm1.authPromptRequest.first { it != null } }
        assertTrue(prompt is AuthPromptRequest.FirstSightingBackup)
        vm1.dismissAuthPrompt()
        assertNull(vm1.authPromptRequest.value)

        // 3. Second sighting while guest suppresses repeat onboarding prompt
        val secondCatchIdDeferred = CompletableDeferred<String>()
        vm1.trySampleCreature(StarterSpecies.samples.last()) {}
        vm1.catchCreature(vm1.pendingDiscovery.value!!) { secondCatchIdDeferred.complete(it) }
        val secondCatchId = withTimeout(5_000L) { secondCatchIdDeferred.await() }
        assertNull(vm1.authPromptRequest.value)

        withTimeout(5_000L) {
            vm1.creaturesState.first { it is UiState.Success && it.data.size == 2 }
        }
        val preRestartCapturedAt = stack1.db.sightingDao().getById(firstCatchId)!!.capturedAtMs
        collector1.cancel()
        prefsCollector1.cancel()

        // 4. Simulate full app process restart (close DB & cancel scopes) while still signed out
        stack1.close()
        activeViewModels.remove(vm1)

        val stack2 = buildAppStack(cloudGateway = gateway, initialUserId = null)
        val vm2 = stack2.viewModel
        val collector2 = launch { vm2.creaturesState.collect() }

        val restoredState = withTimeout(5_000L) {
            vm2.creaturesState.first { it is UiState.Success && it.data.size == 2 }
        } as UiState.Success
        assertTrue(restoredState.data.any { it.id == firstCatchId })
        assertTrue(restoredState.data.any { it.id == secondCatchId })

        // 5. Sign in while network/cloud fails initially -> local UI stays unblocked, retry syncs without duplicates
        gateway.failWrites.set(true)
        vm2.onAuthUserChanged("alice_uid")
        withTimeout(5_000L) {
            vm2.syncStatus.first { it is SyncStatus.Error }
        }
        assertEquals(2, (vm2.creaturesState.value as UiState.Success).data.size)

        // Reconnect and tap retry
        gateway.failWrites.set(false)
        vm2.retryObserveCreatures()
        withTimeout(5_000L) {
            vm2.syncStatus.first { it is SyncStatus.Synced }
        }

        val aliceCloud = gateway.snapshotFor("alice_uid")
        assertEquals(2, aliceCloud.size)
        val uploadedFox = aliceCloud[firstCatchId]!!
        assertEquals("alice_uid", uploadedFox.userId)
        val uploadedCaptureMs = uploadedFox.capturedAt!!.toDate().time
        assertTrue(preRestartCapturedAt - uploadedCaptureMs in 0L..1500L)
        assertEquals(preRestartCapturedAt, stack2.db.sightingDao().getById(firstCatchId)!!.capturedAtMs)
        assertFalse(uploadedFox.photoData.isNullOrBlank())
        assertTrue(aliceCloud.containsKey(secondCatchId))
        collector2.cancel()
    }

    @Test
    fun `cuj2 downloaded scout persists offline after sign out while uninstalled ranger gates download behind auth`() = runBlocking {
        val gateway = FaultInjectingCloudGateway()
        val stack = buildAppStack(cloudGateway = gateway, initialUserId = "alice_uid")
        val vm = stack.viewModel
        val collector = launch { vm.creaturesState.collect() }

        // Install and equip Scout while signed in, and catch an account entry
        installDummyPack(VisionPackId.SCOUT_LITE0)
        vm.selectActiveVisionModel(OfflineVisionModel.SCOUT_LITE0)
        assertEquals(OfflineVisionModel.SCOUT_LITE0, vm.visionCatalogState.value.activeModel)

        val catchDeferred = CompletableDeferred<String>()
        vm.catchCreature(StarterSpecies.samples.first()) { catchDeferred.complete(it) }
        val aliceEntryId = withTimeout(5_000L) { catchDeferred.await() }
        withTimeout(5_000L) {
            gateway.observeRemoteCreatures("alice_uid").first { list ->
                list.any { it.id == aliceEntryId }
            }
        }
        assertTrue(gateway.snapshotFor("alice_uid").containsKey(aliceEntryId))

        // Sign out: Alice's account sightings vanish, but installed Scout stays Ready & usable offline!
        vm.onAuthUserChanged(null)
        withTimeout(5_000L) {
            vm.creaturesState.first { it is UiState.Success && it.data.isEmpty() }
        }
        assertEquals(OfflineVisionModel.SCOUT_LITE0, vm.visionCatalogState.value.activeModel)
        assertTrue(vm.visionCatalogState.value.packs[VisionPackId.SCOUT_LITE0] is VisionPackState.Ready)

        // Scan offline using Scout while unauthenticated
        val scanDeferred = CompletableDeferred<String>()
        vm.scanPhoto(context, Uri.fromFile(samplePhotoFile)) { scanDeferred.complete(it) }
        withTimeout(10_000L) { scanDeferred.await() }
        val scanned = vm.pendingDiscovery.value!!
        assertEquals("Great Grey Owl", scanned.commonName)
        assertEquals(AiEngineSource.SCOUT.storageKey, scanned.aiSource)

        // Attempt to download uninstalled Ranger pack while signed out -> opens download auth prompt
        vm.startVisionPackDownload(VisionPackId.RANGER_LITE2)
        assertEquals(
            AuthPromptRequest.VisionPackDownload(VisionPackId.RANGER_LITE2),
            vm.authPromptRequest.value
        )
        assertTrue(vm.visionCatalogState.value.packs[VisionPackId.RANGER_LITE2] is VisionPackState.NotInstalled)

        // Signing in clears prompt and triggers pending Ranger download (or Downloading state)
        vm.onAuthUserChanged("bob_uid")
        assertNull(vm.authPromptRequest.value)
        val rangerState = vm.visionCatalogState.value.packs[VisionPackId.RANGER_LITE2]
        assertTrue(rangerState !is VisionPackState.NotInstalled)
        vm.cancelVisionPackDownload(VisionPackId.RANGER_LITE2)

        collector.cancel()
    }

    @Test
    fun `cuj3 upgrade user pull restores cloud sightings and switches cleanly to second account without leakage`() = runBlocking {
        val gateway = FaultInjectingCloudGateway()
        val existingAliceSighting = SpeciesEntry(
            id = "alice_legacy_heron",
            userId = "alice_uid",
            speciesKey = "ardea_herodias",
            commonName = "Alice Great Blue Heron",
            scientificName = "Ardea herodias",
            rarity = Rarity.RARE.name,
            habitat = "Wetlands",
            diet = "Carnivore",
            shortDescription = "Pre-existing cloud entry.",
            sourceType = "sample",
            aiSource = AiEngineSource.SAMPLE.storageKey,
            createdAt = LocalSightingEntity.epochMsToTimestamp(1_700_000_005_000L),
            updatedAt = LocalSightingEntity.epochMsToTimestamp(1_700_000_005_000L)
        )
        gateway.seedRemote("alice_uid", listOf(existingAliceSighting))
        gateway.remotePrefs["alice_uid"] = ShortcutPreferences(
            id = "shortcuts",
            userId = "alice_uid",
            pinnedShortcuts = listOf(ShortcutAction.FAVORITES.key),
            showScannerTips = false,
            autoSaveScans = true
        )
        gateway.remotePrefs["bob_uid"] = ShortcutPreferences(
            id = "shortcuts",
            userId = "bob_uid",
            pinnedShortcuts = listOf(ShortcutAction.PICK_PHOTO.key, ShortcutAction.GUIDE.key),
            showScannerTips = true,
            autoSaveScans = false
        )

        // Launch directly as already-signed-in Alice on fresh Room DB (upgrade path)
        val stack = buildAppStack(cloudGateway = gateway, initialUserId = "alice_uid")
        val vm = stack.viewModel
        val collector = launch { vm.creaturesState.collect() }
        val prefsCollector = launch { vm.shortcutPrefs.collect() }

        val alicePulled = withTimeout(5_000L) {
            vm.creaturesState.first { it is UiState.Success && it.data.any { e -> e.id == "alice_legacy_heron" } }
        } as UiState.Success
        assertEquals(listOf("Alice Great Blue Heron"), alicePulled.data.map { it.commonName })
        withTimeout(5_000L) {
            vm.shortcutPrefs.first { it.autoSaveScans && !it.showScannerTips }
        }

        // Sign out -> capture guest creature -> sign in as Bob
        vm.onAuthUserChanged(null)
        withTimeout(5_000L) {
            vm.creaturesState.first { it is UiState.Success && it.data.isEmpty() }
        }
        val guestCatchDeferred = CompletableDeferred<String>()
        vm.catchCreature(StarterSpecies.samples[1]) { guestCatchDeferred.complete(it) }
        val guestId = withTimeout(5_000L) { guestCatchDeferred.await() }

        vm.onAuthUserChanged("bob_uid")
        val bobState = withTimeout(5_000L) {
            vm.creaturesState.first { it is UiState.Success && it.data.any { e -> e.id == guestId } }
        } as UiState.Success
        assertEquals(listOf(guestId), bobState.data.map { it.id })
        assertFalse(bobState.data.any { it.id == "alice_legacy_heron" })
        withTimeout(5_000L) {
            vm.shortcutPrefs.first { !it.autoSaveScans && it.showScannerTips }
        }
        assertTrue(gateway.snapshotFor("bob_uid").containsKey(guestId))
        assertFalse(gateway.snapshotFor("alice_uid").containsKey(guestId))

        // Switch back to Alice: Alice sees ONLY Alice's legacy heron, never Bob's claimed sighting
        vm.onAuthUserChanged("alice_uid")
        val backToAlice = withTimeout(5_000L) {
            vm.creaturesState.first { state ->
                state is UiState.Success &&
                    state.data.any { it.id == "alice_legacy_heron" } &&
                    state.data.none { it.id == guestId }
            }
        } as UiState.Success
        assertEquals(1, backToAlice.data.size)

        collector.cancel()
        prefsCollector.cancel()
    }

    private inner class AppStack(
        val db: WildDexDatabase,
        val prefsScope: CoroutineScope,
        val syncScope: CoroutineScope,
        val repository: WildDexRepository,
        val viewModel: WildDexViewModel
    ) {
        fun close() {
            repository.close()
            if (db.isOpen) db.close()
            syncScope.cancel()
            prefsScope.cancel()
        }
    }

    private class FaultInjectingCloudGateway : CloudSyncGateway {
        private val docsByUser = mutableMapOf<String, MutableMap<String, SpeciesEntry>>()
        private val flowsByUser = mutableMapOf<String, MutableStateFlow<List<SpeciesEntry>>>()

        val remotePrefs = mutableMapOf<String, ShortcutPreferences>()
        val failWrites = AtomicBoolean(false)

        @Synchronized
        fun seedRemote(uid: String, entries: List<SpeciesEntry>) {
            val map = docsByUser.getOrPut(uid) { linkedMapOf() }
            entries.forEach { map[it.id] = it }
            flowFor(uid).value = map.values.toList()
        }

        @Synchronized
        fun snapshotFor(uid: String): Map<String, SpeciesEntry> =
            docsByUser[uid]?.toMap() ?: emptyMap()

        private fun flowFor(uid: String): MutableStateFlow<List<SpeciesEntry>> =
            flowsByUser.getOrPut(uid) { MutableStateFlow(docsByUser[uid]?.values?.toList() ?: emptyList()) }

        override fun observeRemoteCreatures(uid: String): Flow<List<SpeciesEntry>> =
            synchronized(this) { flowFor(uid) }.map { it.toList() }

        override suspend fun pushCreate(
            uid: String,
            creatureId: String,
            entry: SpeciesEntry,
            capturedAt: Timestamp?
        ): Result<Unit> {
            if (failWrites.get()) {
                return Result.failure(IllegalStateException("Device offline"))
            }
            synchronized(this) {
                val map = docsByUser.getOrPut(uid) { linkedMapOf() }
                map[creatureId] = entry.copy(
                    id = creatureId,
                    userId = uid,
                    capturedAt = capturedAt ?: entry.capturedAt,
                    createdAt = LocalSightingEntity.epochMsToTimestamp(1_750_000_000_000L),
                    updatedAt = LocalSightingEntity.epochMsToTimestamp(1_750_000_000_000L)
                )
                flowFor(uid).value = map.values.toList()
            }
            return Result.success(Unit)
        }

        override suspend fun pushUpdate(
            uid: String,
            creatureId: String,
            commonName: String,
            favorite: Boolean
        ): Result<Unit> {
            if (failWrites.get()) {
                return Result.failure(IllegalStateException("Device offline"))
            }
            synchronized(this) {
                val map = docsByUser.getOrPut(uid) { linkedMapOf() }
                val existing = map[creatureId]
                    ?: return Result.failure(SyncPushException(SyncPushFailureKind.NOT_FOUND, "Missing $creatureId"))
                map[creatureId] = existing.copy(commonName = commonName, favorite = favorite)
                flowFor(uid).value = map.values.toList()
            }
            return Result.success(Unit)
        }

        override suspend fun pushDelete(uid: String, creatureId: String): Result<Unit> {
            if (failWrites.get()) {
                return Result.failure(IllegalStateException("Device offline"))
            }
            synchronized(this) {
                val map = docsByUser.getOrPut(uid) { linkedMapOf() }
                map.remove(creatureId)
                flowFor(uid).value = map.values.toList()
            }
            return Result.success(Unit)
        }

        override suspend fun fetchRemotePreferences(uid: String): Result<ShortcutPreferences?> =
            Result.success(synchronized(this) { remotePrefs[uid] })

        override suspend fun upsertPreferences(uid: String, prefs: ShortcutPreferences): Result<Unit> {
            if (failWrites.get()) {
                return Result.failure(IllegalStateException("Device offline"))
            }
            synchronized(this) {
                remotePrefs[uid] = prefs.copy(id = "shortcuts", userId = uid)
            }
            return Result.success(Unit)
        }
    }
}
