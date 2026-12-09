package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.models.ShortcutAction
import com.example.data.models.ShortcutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalPreferencesStoreTest {

    private lateinit var context: Context
    private lateinit var prefsFile: File
    private lateinit var scope: CoroutineScope
    private lateinit var store: LocalPreferencesStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefsFile = File(context.filesDir, "test_prefs_${System.nanoTime()}.preferences_pb")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = createStore(scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        prefsFile.delete()
    }

    private fun createStore(storeScope: CoroutineScope): LocalPreferencesStore =
        LocalPreferencesStore(
            PreferenceDataStoreFactory.create(
                scope = storeScope,
                produceFile = { prefsFile }
            )
        )

    @Test
    fun `shortcut and onboarding preferences persist across store recreation`() = runBlocking {
        val initial = store.localShortcutStateFlow.first()
        assertEquals(ShortcutAction.defaultPinnedKeys, initial.preferences.pinnedShortcuts)
        assertTrue(initial.preferences.showScannerTips)
        assertFalse(initial.preferences.autoSaveScans)
        assertFalse(initial.syncPending)

        store.updateShortcutPreferences(
            pinnedKeys = listOf("PICK_PHOTO", "FAVORITES"),
            showScannerTips = false,
            autoSaveScans = true,
            markSyncPending = true,
            nowMs = 123456L
        )
        store.markPostFirstCatchPromptShown()
        store.recordSignedInAccount("uid_123")

        // Close first DataStore scope and reopen from same file
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = createStore(scope)

        val reloaded = store.localShortcutStateFlow.first()
        assertEquals(listOf("PICK_PHOTO", "FAVORITES"), reloaded.preferences.pinnedShortcuts)
        assertFalse(reloaded.preferences.showScannerTips)
        assertTrue(reloaded.preferences.autoSaveScans)
        assertTrue(reloaded.syncPending)
        assertEquals(123456L, reloaded.updatedAtMs)

        val onboarding = store.onboardingStateFlow.first()
        assertTrue(onboarding.hasShownPostFirstCatchPrompt)
        assertTrue(onboarding.hasEverSignedIn)
        assertEquals("uid_123", onboarding.lastSignedInUid)

        store.clearSignedOutSessionState()
        val afterSignOut = store.onboardingStateFlow.first()
        assertFalse(afterSignOut.hasEverSignedIn)
        assertNull(afterSignOut.lastSignedInUid)
        assertTrue(afterSignOut.hasShownPostFirstCatchPrompt)
    }

    @Test
    fun `remote preferences overwrite only when local changes are not pending sync`() = runBlocking {
        // Local pending change should NOT be overwritten by remote
        store.updateShortcutPreferences(
            pinnedKeys = listOf("GUIDE"),
            showScannerTips = false,
            autoSaveScans = true,
            markSyncPending = true
        )
        store.applyRemotePreferencesIfNotPending(
            ShortcutPreferences(
                pinnedShortcuts = listOf("PICK_PHOTO"),
                showScannerTips = true,
                autoSaveScans = false
            )
        )
        val stillLocal = store.localShortcutStateFlow.first()
        assertEquals(listOf("GUIDE"), stillLocal.preferences.pinnedShortcuts)
        assertTrue(stillLocal.preferences.autoSaveScans)
        assertTrue(stillLocal.syncPending)

        // Once marked synced, remote preferences apply cleanly
        store.markPreferencesSynced()
        store.applyRemotePreferencesIfNotPending(
            ShortcutPreferences(
                pinnedShortcuts = listOf("PICK_PHOTO", "TRY_SAMPLE"),
                showScannerTips = true,
                autoSaveScans = false
            )
        )
        val afterSync = store.localShortcutStateFlow.first()
        assertEquals(listOf("PICK_PHOTO", "TRY_SAMPLE"), afterSync.preferences.pinnedShortcuts)
        assertFalse(afterSync.preferences.autoSaveScans)
        assertFalse(afterSync.syncPending)
    }
}
