package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.ShortcutAction
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class WildDexRepositoryTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var prefsFile: File
    private lateinit var prefsScope: CoroutineScope
    private lateinit var database: WildDexDatabase
    private lateinit var repository: WildDexRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val id = System.nanoTime()
        dbFile = File(context.filesDir, "repo_test_$id.db")
        prefsFile = File(context.filesDir, "repo_prefs_$id.preferences_pb")
        prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        database = openDb()
        repository = WildDexRepository(
            localSightingsStore = LocalSightingsStore(database),
            localPreferencesStore = LocalPreferencesStore(
                PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile })
            )
        )
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        if (::prefsScope.isInitialized) prefsScope.cancel()
        dbFile.delete()
        prefsFile.delete()
    }

    private fun openDb(): WildDexDatabase =
        Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()

    private fun sampleSpecies(name: String = "Barn Owl", key: String = "tyto_alba"): SpeciesEntry =
        SpeciesEntry(
            speciesKey = key,
            commonName = name,
            scientificName = "Tyto alba",
            rarity = Rarity.RARE.name,
            habitat = "Open Countryside",
            diet = "Carnivore",
            shortDescription = "Silent night hunter.",
            sourceType = "scanned",
            aiSource = AiEngineSource.OBSERVER.storageKey,
            confidenceScore = 0.91
        )

    @Test
    fun `guest crud and shortcut preferences succeed offline without auth`() = runBlocking {
        val savedId = repository.saveCreature(null, sampleSpecies()).getOrThrow()
        assertTrue(savedId.isNotBlank())

        var guestList = repository.observeCreatures(null).first()
        assertEquals(1, guestList.size)
        assertEquals("Barn Owl", guestList.first().commonName)

        assertTrue(repository.toggleFavorite(null, savedId, true).isSuccess)
        assertTrue(repository.renameCreature(null, savedId, "Hootie", favorite = true).isSuccess)
        guestList = repository.observeCreatures(null).first()
        assertTrue(guestList.first().favorite)
        assertEquals("Hootie", guestList.first().commonName)

        val snapshot = repository.releaseCreature(null, savedId).getOrThrow()
        assertTrue(repository.observeCreatures(null).first().isEmpty())

        repository.restoreReleasedCreature(null, snapshot).getOrThrow()
        assertEquals(1, repository.observeCreatures(null).first().size)

        repository.saveShortcutPreferences(
            ShortcutPreferences(
                id = "shortcuts",
                pinnedShortcuts = listOf(ShortcutAction.PICK_PHOTO.key),
                showScannerTips = false,
                autoSaveScans = true
            )
        ).getOrThrow()

        val prefs = repository.observeShortcutPreferences().first()
        assertFalse(prefs.showScannerTips)
        assertTrue(prefs.autoSaveScans)
        assertEquals(listOf(ShortcutAction.PICK_PHOTO.key), prefs.pinnedShortcuts)
    }

    @Test
    fun `repository enforces isolation between signed-in accounts and guest view`() = runBlocking {
        val aliceId = repository.saveCreature("alice_uid", sampleSpecies("Alice Fox", "vulpes_vulpes")).getOrThrow()
        val guestId = repository.saveCreature(null, sampleSpecies("Guest Frog", "rana_temporaria")).getOrThrow()

        // Guest only sees Guest Frog, never Alice Fox
        val guestVisible = repository.observeCreatures(null).first()
        assertEquals(listOf(guestId), guestVisible.map { it.id })

        // Guest cannot mutate or release Alice's record
        assertTrue(repository.toggleFavorite(null, aliceId, true).isFailure)
        assertTrue(repository.releaseCreature(null, aliceId).isFailure)

        // Alice still has her record untouched
        val aliceVisible = repository.observeCreatures("alice_uid").first().map { it.id }.toSet()
        assertTrue(aliceId in aliceVisible)
        assertFalse(repository.observeCreatures("bob_uid").first().any { it.id == aliceId })
    }
}
