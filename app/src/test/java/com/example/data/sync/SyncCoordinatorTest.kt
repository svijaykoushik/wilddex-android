package com.example.data.sync

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingEntity
import com.example.data.local.LocalSightingsStore
import com.example.data.local.LocalSyncState
import com.example.data.local.WildDexDatabase
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.ShortcutAction
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.data.repository.WildDexRepository
import com.example.util.CapturedPhotoStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncCoordinatorTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var prefsFile: File
    private lateinit var storeScope: CoroutineScope
    private lateinit var syncScope: CoroutineScope
    private lateinit var database: WildDexDatabase
    private lateinit var localSightingsStore: LocalSightingsStore
    private lateinit var localPreferencesStore: LocalPreferencesStore
    private lateinit var fakeGateway: FakeCloudSyncGateway
    private lateinit var coordinator: SyncCoordinator

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "captured_photos").deleteRecursively()

        val id = System.nanoTime()
        dbFile = File(context.filesDir, "sync_test_$id.db")
        prefsFile = File(context.filesDir, "sync_prefs_$id.preferences_pb")
        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        database = Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        localSightingsStore = LocalSightingsStore(database)
        localPreferencesStore = LocalPreferencesStore(
            PreferenceDataStoreFactory.create(scope = storeScope, produceFile = { prefsFile })
        )
        fakeGateway = FakeCloudSyncGateway()
        coordinator = SyncCoordinator(
            localSightingsStore = localSightingsStore,
            localPreferencesStore = localPreferencesStore,
            cloudGateway = fakeGateway,
            appContext = context,
            scope = syncScope,
            nowProvider = { TEST_NOW_MS }
        )
    }

    @After
    fun tearDown() {
        coordinator.setActiveAccount(null)
        syncScope.cancel()
        if (::database.isInitialized) database.close()
        storeScope.cancel()
        dbFile.delete()
        prefsFile.delete()
        File(context.filesDir, "captured_photos").deleteRecursively()
    }

    private fun sampleSpecies(
        id: String = "",
        name: String = "Red Fox",
        key: String = "vulpes_vulpes",
        photoUri: String? = null,
        photoData: String? = null,
        capturedAtMs: Long? = null
    ): SpeciesEntry = SpeciesEntry(
        id = id,
        speciesKey = key,
        commonName = name,
        scientificName = "Vulpes vulpes",
        rarity = Rarity.UNCOMMON.name,
        habitat = "Woodlands",
        diet = "Omnivore",
        shortDescription = "Clever twilight runner.",
        abilities = listOf(Ability("Agility", 0.85f)),
        moves = listOf(Move("Pounce", "Agile")),
        lore = Lore("Scientific", "Folklore", "Poetic"),
        favorite = false,
        sourceType = "scanned",
        aiSource = AiEngineSource.OBSERVER.storageKey,
        confidenceScore = 0.92,
        photoUri = photoUri,
        photoData = photoData,
        capturedAt = capturedAtMs?.let { LocalSightingEntity.epochMsToTimestamp(it) },
        createdAt = capturedAtMs?.let { LocalSightingEntity.epochMsToTimestamp(it) }
    )

    private suspend fun createSavedLocalPhotoUri(): String {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(210, 95, 40))
        }
        return try {
            CapturedPhotoStore.persistLocalPhotoOnly(context, bmp)!!
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun `guest sighting claim preserves capturedAtMs and lazily encodes photo on sign in`() = runBlocking {
        val offlineCaptureMs = 1_700_000_000_000L
        val localUri = createSavedLocalPhotoUri()
        val guestSaved = localSightingsStore.saveNewSighting(
            entry = sampleSpecies(name = "Guest Fox", photoUri = localUri),
            activeUid = null,
            nowMs = offlineCaptureMs
        )
        assertEquals(LocalSyncState.LOCAL_ONLY, guestSaved.syncState)
        assertNull(guestSaved.ownerUid)

        // Sign in explicitly as Alice
        val result = coordinator.syncPendingNow("alice_uid")
        assertTrue(result.isSuccess)

        val remote = fakeGateway.snapshotFor("alice_uid")[guestSaved.localId]
        assertNotNull(remote)
        assertEquals("Guest Fox", remote!!.commonName)
        assertEquals("alice_uid", remote.userId)
        assertEquals(offlineCaptureMs, remote.capturedAt!!.toDate().time)
        // Server sync timestamp differs from historical capture time
        assertTrue(remote.createdAt!!.toDate().time > offlineCaptureMs)
        assertFalse(remote.photoData.isNullOrBlank())

        val syncedLocal = database.sightingDao().getById(guestSaved.localId)!!
        assertEquals("alice_uid", syncedLocal.ownerUid)
        assertEquals(LocalSyncState.SYNCED, syncedLocal.syncState)
        assertEquals(offlineCaptureMs, syncedLocal.capturedAtMs)
        assertNull(syncedLocal.lastSyncError)
    }

    @Test
    fun `partial upload failure retains pending state and retries deterministically without duplicating`() = runBlocking {
        val s1 = localSightingsStore.saveNewSighting(
            entry = sampleSpecies(id = "sighting_1", name = "First Heron"),
            activeUid = null,
            nowMs = 1_700_000_010_000L
        )
        val s2 = localSightingsStore.saveNewSighting(
            entry = sampleSpecies(id = "sighting_2", name = "Second Mink"),
            activeUid = null,
            nowMs = 1_700_000_020_000L
        )

        // Inject transient network failure for sighting_2 only
        fakeGateway.failCreateIds.add(s2.localId)

        val firstPass = coordinator.syncPendingNow("alice_uid")
        assertTrue(firstPass.isFailure)
        assertTrue(coordinator.syncStatus.value is SyncStatus.Error)

        // First sighting synced; second remains PENDING_CREATE with error recorded
        assertEquals(LocalSyncState.SYNCED, database.sightingDao().getById(s1.localId)!!.syncState)
        val secondEntity = database.sightingDao().getById(s2.localId)!!
        assertEquals(LocalSyncState.PENDING_CREATE, secondEntity.syncState)
        assertEquals("Simulated transient upload failure", secondEntity.lastSyncError)
        assertEquals(1, fakeGateway.createCallsFor(s1.localId))
        assertEquals(1, fakeGateway.createCallsFor(s2.localId))

        // Clear fault and retry: s1 MUST NOT be re-uploaded; s2 uploads cleanly to exact ID
        fakeGateway.failCreateIds.clear()
        val retryPass = coordinator.syncPendingNow("alice_uid")
        assertTrue(retryPass.isSuccess)
        assertTrue(coordinator.syncStatus.value is SyncStatus.Synced)

        assertEquals(1, fakeGateway.createCallsFor(s1.localId))
        assertEquals(2, fakeGateway.createCallsFor(s2.localId))
        assertEquals(2, fakeGateway.snapshotFor("alice_uid").size)
        val finalSecond = database.sightingDao().getById(s2.localId)!!
        assertEquals(LocalSyncState.SYNCED, finalSecond.syncState)
        assertNull(finalSecond.lastSyncError)
    }

    @Test
    fun `offline updates not-found recovery and tombstones sync cleanly without clobbering dirty rows`() = runBlocking {
        val rowA = localSightingsStore.saveNewSighting(
            entry = sampleSpecies(id = "doc_a", name = "Marsh Wren"),
            activeUid = "alice_uid",
            nowMs = 1_700_000_030_000L
        )
        val rowB = localSightingsStore.saveNewSighting(
            entry = sampleSpecies(id = "doc_b", name = "Brook Trout"),
            activeUid = "alice_uid",
            nowMs = 1_700_000_040_000L
        )
        assertTrue(coordinator.syncPendingNow("alice_uid").isSuccess)

        // Edit rowA locally while rowA was deleted on server (simulated NOT_FOUND recovery),
        // and tombstone rowB locally.
        localSightingsStore.renameSighting(rowA.localId, "Renamed Wren", favorite = true, activeUid = "alice_uid")
        localSightingsStore.releaseSighting(rowB.localId, activeUid = "alice_uid")
        fakeGateway.removeSilently("alice_uid", rowA.localId)

        // Remote snapshot comes in stale BEFORE push runs — must NOT wipe out local dirty edit or tombstone!
        fakeGateway.pushRemoteSnapshot("alice_uid", listOf(rowB.toSpeciesEntry().copy(userId = "alice_uid")))
        val reconcileRes = coordinator.reconcileAndSyncNow("alice_uid", fakeGateway.snapshotFor("alice_uid").values.toList())
        assertTrue(reconcileRes.isSuccess)

        // rowA was recreated via NOT_FOUND fallback with preserved local edits; rowB was deleted locally & remotely
        val remoteAfter = fakeGateway.snapshotFor("alice_uid")
        assertEquals("Renamed Wren", remoteAfter[rowA.localId]?.commonName)
        assertTrue(remoteAfter[rowA.localId]?.favorite == true)
        assertNull(remoteAfter[rowB.localId])
        assertNull(database.sightingDao().getById(rowB.localId))
        assertEquals(LocalSyncState.SYNCED, database.sightingDao().getById(rowA.localId)?.syncState)
    }

    @Test
    fun `remote photoData materializes into local file on pull without redundant re-writes`() = runBlocking {
        val localUri = createSavedLocalPhotoUri()
        val encodedBase64 = CapturedPhotoStore.encodeCloudBase64FromLocalUri(localUri)!!
        File(android.net.Uri.parse(localUri).path!!).delete()

        val cloudEntry = sampleSpecies(
            id = "cloud_otter_1",
            name = "River Otter",
            key = "lutra_lutra",
            photoUri = "file:///missing/device/path.jpg",
            photoData = encodedBase64,
            capturedAtMs = 1_700_000_050_000L
        ).copy(
            userId = "alice_uid",
            createdAt = LocalSightingEntity.epochMsToTimestamp(1_700_000_060_000L)
        )

        fakeGateway.pushRemoteSnapshot("alice_uid", listOf(cloudEntry))
        assertTrue(coordinator.reconcileAndSyncNow("alice_uid", listOf(cloudEntry)).isSuccess)

        val localRow = database.sightingDao().getById("cloud_otter_1")!!
        assertEquals(1_700_000_050_000L, localRow.capturedAtMs)
        val materializedFile = CapturedPhotoStore.resolveLocalPhotoFile(localRow.photoUri)
        assertNotNull(materializedFile)
        val firstPath = localRow.photoUri

        // Second reconciliation reuses existing materialized local file path
        assertTrue(coordinator.reconcileAndSyncNow("alice_uid", listOf(cloudEntry)).isSuccess)
        val afterSecondPull = database.sightingDao().getById("cloud_otter_1")!!
        assertEquals(firstPath, afterSecondPull.photoUri)
    }

    @Test
    fun `account switching keeps cloud collections and preferences strictly isolated`() = runBlocking {
        val repository = WildDexRepository(
            localSightingsStore = localSightingsStore,
            localPreferencesStore = localPreferencesStore,
            cloudGateway = fakeGateway,
            appContext = context,
            syncScope = syncScope
        )

        // Alice has pre-existing cloud data and preferences
        fakeGateway.pushRemoteSnapshot(
            "alice_uid",
            listOf(
                sampleSpecies(id = "alice_deer", name = "Alice Roe Deer", capturedAtMs = 1_700_000_100_000L)
                    .copy(userId = "alice_uid")
            )
        )
        fakeGateway.remotePrefs["alice_uid"] = ShortcutPreferences(
            id = "shortcuts",
            userId = "alice_uid",
            pinnedShortcuts = listOf(ShortcutAction.FAVORITES.key),
            showScannerTips = false,
            autoSaveScans = true
        )
        fakeGateway.remotePrefs["bob_uid"] = ShortcutPreferences(
            id = "shortcuts",
            userId = "bob_uid",
            pinnedShortcuts = listOf(ShortcutAction.PICK_PHOTO.key, ShortcutAction.GUIDE.key),
            showScannerTips = true,
            autoSaveScans = false
        )

        repository.setActiveAccount("alice_uid")
        val aliceList = withTimeout(5_000L) {
            repository.observeCreatures("alice_uid").first { list -> list.any { it.id == "alice_deer" } }
        }
        assertEquals(listOf("Alice Roe Deer"), aliceList.map { it.commonName })
        withTimeout(5_000L) {
            repository.observeShortcutPreferences().first { it.autoSaveScans }
        }

        // Alice modifies preference before signing out
        localPreferencesStore.clearSignedOutSessionState()
        repository.setActiveAccount(null)

        // Signed out sees empty collection and captures a guest sighting
        assertTrue(repository.observeCreatures(null).first().isEmpty())
        val guestId = repository.saveCreature(null, sampleSpecies(name = "Guest Lynx")).getOrThrow()

        // Bob signs in: sees Guest Lynx (claimed into Bob's cloud) + Bob's cloud prefs, NEVER Alice's Deer
        repository.setActiveAccount("bob_uid")
        val bobList = withTimeout(5_000L) {
            repository.observeCreatures("bob_uid").first { list -> list.any { it.id == guestId } }
        }
        assertEquals(listOf("Guest Lynx"), bobList.map { it.commonName })
        assertFalse(bobList.any { it.id == "alice_deer" })

        withTimeout(5_000L) {
            repository.observeShortcutPreferences().first { !it.autoSaveScans && it.showScannerTips }
        }
        assertTrue(fakeGateway.snapshotFor("bob_uid").containsKey(guestId))
        assertFalse(fakeGateway.snapshotFor("alice_uid").containsKey(guestId))
    }

    private class FakeCloudSyncGateway : CloudSyncGateway {
        private val docsByUser = mutableMapOf<String, MutableMap<String, SpeciesEntry>>()
        private val flowsByUser = mutableMapOf<String, MutableStateFlow<List<SpeciesEntry>>>()
        private val createAttemptCounts = mutableMapOf<String, AtomicInteger>()

        val remotePrefs = mutableMapOf<String, ShortcutPreferences>()
        val failCreateIds = CopyOnWriteArrayList<String>()

        @Synchronized
        fun snapshotFor(uid: String): Map<String, SpeciesEntry> =
            docsByUser[uid]?.toMap() ?: emptyMap()

        @Synchronized
        fun createCallsFor(creatureId: String): Int =
            createAttemptCounts[creatureId]?.get() ?: 0

        @Synchronized
        fun removeSilently(uid: String, creatureId: String) {
            docsByUser[uid]?.remove(creatureId)
        }

        @Synchronized
        fun pushRemoteSnapshot(uid: String, entries: List<SpeciesEntry>) {
            val map = docsByUser.getOrPut(uid) { linkedMapOf() }
            map.clear()
            for (e in entries) {
                if (e.id.isNotBlank()) map[e.id] = e
            }
            flowFor(uid).value = map.values.toList()
        }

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
            val attempts = synchronized(this) {
                createAttemptCounts.getOrPut(creatureId) { AtomicInteger(0) }.incrementAndGet()
            }
            if (creatureId in failCreateIds) {
                return Result.failure(IllegalStateException("Simulated transient upload failure"))
            }
            synchronized(this) {
                val map = docsByUser.getOrPut(uid) { linkedMapOf() }
                val stored = entry.copy(
                    id = creatureId,
                    userId = uid,
                    capturedAt = capturedAt ?: entry.capturedAt,
                    createdAt = LocalSightingEntity.epochMsToTimestamp(TEST_NOW_MS + attempts),
                    updatedAt = LocalSightingEntity.epochMsToTimestamp(TEST_NOW_MS + attempts)
                )
                map[creatureId] = stored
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
            synchronized(this) {
                val map = docsByUser.getOrPut(uid) { linkedMapOf() }
                val existing = map[creatureId]
                    ?: return Result.failure(SyncPushException(SyncPushFailureKind.NOT_FOUND, "Missing $creatureId"))
                map[creatureId] = existing.copy(
                    commonName = commonName,
                    favorite = favorite,
                    updatedAt = LocalSightingEntity.epochMsToTimestamp(TEST_NOW_MS)
                )
                flowFor(uid).value = map.values.toList()
            }
            return Result.success(Unit)
        }

        override suspend fun pushDelete(uid: String, creatureId: String): Result<Unit> {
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
            synchronized(this) {
                remotePrefs[uid] = prefs.copy(id = "shortcuts", userId = uid)
            }
            return Result.success(Unit)
        }
    }

    companion object {
        private const val TEST_NOW_MS = 1_750_000_000_000L
    }
}
