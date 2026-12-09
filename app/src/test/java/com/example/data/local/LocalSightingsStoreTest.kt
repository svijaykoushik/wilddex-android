package com.example.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalSightingsStoreTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var database: WildDexDatabase
    private lateinit var store: LocalSightingsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = File(context.filesDir, "test_wilddex_${System.nanoTime()}.db")
        database = openDatabase()
        store = LocalSightingsStore(database)
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
        dbFile.delete()
    }

    private fun openDatabase(): WildDexDatabase =
        Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()

    private fun sampleEntry(
        id: String = "",
        name: String = "Red Fox",
        speciesKey: String = "vulpes_vulpes",
        createdAtMs: Long? = null
    ): SpeciesEntry = SpeciesEntry(
        id = id,
        speciesKey = speciesKey,
        commonName = name,
        scientificName = "Vulpes vulpes",
        rarity = Rarity.UNCOMMON.name,
        habitat = "Forests & Meadows",
        diet = "Omnivore",
        shortDescription = "Clever woodland runner.",
        abilities = listOf(Ability("Agility", 0.85f)),
        moves = listOf(Move("Pounce", "Agile")),
        lore = Lore("Scientific note", "Folklore note", "Poetic note"),
        favorite = false,
        sourceType = "scanned",
        aiSource = AiEngineSource.OBSERVER.storageKey,
        confidenceScore = 0.88,
        photoUri = "file:///tmp/fox.jpg",
        createdAt = createdAtMs?.let { LocalSightingEntity.epochMsToTimestamp(it) }
    )

    @Test
    fun `guest sightings survive database restart and preserve capture timestamp`() = runBlocking {
        val captureTimeMs = 1_700_000_000_123L
        val saved = store.saveNewSighting(
            entry = sampleEntry(name = "Backyard Fox"),
            activeUid = null,
            nowMs = captureTimeMs
        )

        assertEquals(LocalSyncState.LOCAL_ONLY, saved.syncState)
        assertNull(saved.ownerUid)
        assertEquals(captureTimeMs, saved.capturedAtMs)

        // Simulate app restart by closing and reopening Room database file
        database.close()
        database = openDatabase()
        store = LocalSightingsStore(database)

        val loaded = store.observeSightings(activeUid = null).first()
        assertEquals(1, loaded.size)
        val entry = loaded.first()
        assertEquals(saved.localId, entry.id)
        assertEquals("Backyard Fox", entry.commonName)
        assertEquals(0.88, entry.confidenceScore!!, 0.001)
        assertEquals(captureTimeMs, entry.createdAt!!.toDate().time)

        // Mutating favorite & name preserves original capturedAtMs and keeps LOCAL_ONLY
        val favUpdated = store.toggleFavorite(saved.localId, favorite = true, activeUid = null, nowMs = captureTimeMs + 5000L)
        assertNotNull(favUpdated)
        assertEquals(LocalSyncState.LOCAL_ONLY, favUpdated!!.syncState)
        assertEquals(captureTimeMs, favUpdated.capturedAtMs)

        val renamed = store.renameSighting(saved.localId, "Rusty", favorite = true, activeUid = null, nowMs = captureTimeMs + 9000L)
        assertNotNull(renamed)
        assertEquals("Rusty", renamed!!.commonName)
        assertEquals(LocalSyncState.LOCAL_ONLY, renamed.syncState)
        assertEquals(captureTimeMs, renamed.capturedAtMs)
    }

    @Test
    fun `account isolation hides other accounts records and claims only guest records`() = runBlocking {
        val aliceCapture = store.saveNewSighting(
            entry = sampleEntry(id = "alice_doc", name = "Alice Owl"),
            activeUid = "alice_uid",
            nowMs = 1_700_000_100_000L
        )
        store.markSynced(aliceCapture.localId, "alice_uid", nowMs = 1_700_000_101_000L)

        // Sign out: Alice's record must NOT be visible to guest
        assertTrue(store.observeSightings(activeUid = null).first().isEmpty())

        // Create a guest sighting while signed out
        val guestTime = 1_700_000_200_000L
        val guestSighting = store.saveNewSighting(
            entry = sampleEntry(name = "Guest Robin"),
            activeUid = null,
            nowMs = guestTime
        )
        assertEquals(1, store.observeSightings(activeUid = null).first().size)

        // Bob signs in: sees guest sighting (claimable) and NOT Alice's sighting
        val claimedCount = store.claimGuestSightings("bob_uid", nowMs = 1_700_000_300_000L)
        assertEquals(1, claimedCount)

        val bobVisible = store.observeSightings(activeUid = "bob_uid").first()
        assertEquals(1, bobVisible.size)
        assertEquals("Guest Robin", bobVisible.first().commonName)
        assertEquals(guestTime, bobVisible.first().createdAt!!.toDate().time)

        val bobPending = store.getPendingSyncForOwner("bob_uid")
        assertEquals(1, bobPending.size)
        assertEquals(LocalSyncState.PENDING_CREATE, bobPending.first().syncState)
        assertEquals("bob_uid", bobPending.first().ownerUid)
        assertEquals(guestTime, bobPending.first().capturedAtMs)

        // Alice signs back in: Alice sees only Alice's sighting, never Bob's claimed sighting
        val aliceVisible = store.observeSightings(activeUid = "alice_uid").first()
        assertEquals(1, aliceVisible.size)
        assertEquals("Alice Owl", aliceVisible.first().commonName)

        // Signing out hides Bob's and Alice's sightings
        assertTrue(store.observeSightings(activeUid = null).first().isEmpty())
    }

    @Test
    fun `unsynced release deletes immediately and undo restores as local only`() = runBlocking {
        val guest = store.saveNewSighting(sampleEntry(name = "Local Toad"), activeUid = null, nowMs = 1_700_000_010_000L)
        val releasedGuest = store.releaseSighting(guest.localId, activeUid = null)
        assertNotNull(releasedGuest)
        assertNull(database.sightingDao().getById(guest.localId))
        assertTrue(store.observeSightings(null).first().isEmpty())

        store.restoreSighting(releasedGuest!!, activeUid = null, nowMs = 1_700_000_020_000L)
        val restoredGuest = store.observeSightings(null).first()
        assertEquals(1, restoredGuest.size)
        assertEquals(1_700_000_010_000L, restoredGuest.first().createdAt!!.toDate().time)
    }

    @Test
    fun `synced release uses tombstone and undo restores cleanly before and after cloud delete`() = runBlocking {
        val synced = store.saveNewSighting(sampleEntry(id = "synced_1", name = "Synced Hawk"), activeUid = "alice", nowMs = 1_700_000_030_000L)
        store.markSynced(synced.localId, "alice")

        val releasedSynced = store.releaseSighting(synced.localId, activeUid = "alice")
        assertNotNull(releasedSynced)
        assertEquals(LocalSyncState.SYNCED, releasedSynced!!.syncState)
        assertTrue(store.observeSightings("alice").first().isEmpty())
        assertEquals(LocalSyncState.PENDING_DELETE, database.sightingDao().getById(synced.localId)!!.syncState)

        val restoredBeforeSync = store.restoreSighting(releasedSynced, activeUid = "alice")
        assertEquals(LocalSyncState.SYNCED, restoredBeforeSync.syncState)
        assertEquals(1, store.observeSightings("alice").first().size)

        // Release again and complete sync deletion -> tombstone removed -> undo recreates as PENDING_CREATE
        val releasedAgain = store.releaseSighting(synced.localId, activeUid = "alice")!!
        store.markSynced(synced.localId, "alice")
        assertNull(database.sightingDao().getById(synced.localId))

        val restoredAfterCloudDelete = store.restoreSighting(releasedAgain, activeUid = "alice")
        assertEquals(LocalSyncState.PENDING_CREATE, restoredAfterCloudDelete.syncState)
        assertEquals(1_700_000_030_000L, restoredAfterCloudDelete.capturedAtMs)
    }

    @Test
    fun `reconcileRemoteEntries preserves pending local edits and deletes and blocks cross-account collisions`() = runBlocking {
        // Alice has a SYNCED row, a PENDING_UPDATE row, and a PENDING_DELETE tombstone
        val syncedRow = store.saveNewSighting(sampleEntry(id = "r_synced", name = "Old Synced"), "alice", nowMs = 1000L)
        store.markSynced(syncedRow.localId, "alice", nowMs = 1000L)

        val dirtyRow = store.saveNewSighting(sampleEntry(id = "r_dirty", name = "Local Nickname"), "alice", nowMs = 2000L)
        store.markSynced(dirtyRow.localId, "alice", nowMs = 2000L)
        store.renameSighting(dirtyRow.localId, "Edited Locally", favorite = true, activeUid = "alice", nowMs = 2500L)

        val deletedRow = store.saveNewSighting(sampleEntry(id = "r_deleted", name = "Deleted Locally"), "alice", nowMs = 3000L)
        store.markSynced(deletedRow.localId, "alice", nowMs = 3000L)
        store.releaseSighting(deletedRow.localId, "alice", nowMs = 3500L)

        val staleRemoteRow = store.saveNewSighting(sampleEntry(id = "r_stale", name = "Removed Elsewhere"), "alice", nowMs = 4000L)
        store.markSynced(staleRemoteRow.localId, "alice", nowMs = 4000L)

        // Bob owns an isolated record with id "collision_id"
        store.saveNewSighting(sampleEntry(id = "collision_id", name = "Bob Exclusive"), "bob", nowMs = 5000L)

        // Reconcile remote snapshot for Alice
        store.reconcileRemoteEntries(
            uid = "alice",
            remoteEntries = listOf(
                sampleEntry(id = "r_synced", name = "Updated Remotely", createdAtMs = 1000L),
                sampleEntry(id = "r_dirty", name = "Stale Cloud Name", createdAtMs = 2000L),
                sampleEntry(id = "r_deleted", name = "Still In Cloud", createdAtMs = 3000L),
                sampleEntry(id = "r_new_remote", name = "New From Other Device", createdAtMs = 6000L),
                sampleEntry(id = "collision_id", name = "Should Not Overwrite Bob", createdAtMs = 7000L)
            )
        )

        val aliceVisible = store.observeSightings("alice").first().associateBy { it.id }
        assertEquals("Updated Remotely", aliceVisible["r_synced"]?.commonName)
        assertEquals("Edited Locally", aliceVisible["r_dirty"]?.commonName)
        assertNull(aliceVisible["r_deleted"])
        assertNull(aliceVisible["r_stale"])
        assertEquals("New From Other Device", aliceVisible["r_new_remote"]?.commonName)
        assertNull(aliceVisible["collision_id"])

        // Bob's row stayed completely intact
        val bobVisible = store.observeSightings("bob").first()
        assertEquals(1, bobVisible.size)
        assertEquals("Bob Exclusive", bobVisible.first().commonName)
    }
}
