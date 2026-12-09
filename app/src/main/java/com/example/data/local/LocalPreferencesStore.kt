package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.data.models.ShortcutAction
import com.example.data.models.ShortcutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class LocalShortcutPreferencesState(
    val preferences: ShortcutPreferences = ShortcutPreferences(
        id = "shortcuts",
        userId = "",
        pinnedShortcuts = ShortcutAction.defaultPinnedKeys,
        showScannerTips = true,
        autoSaveScans = false
    ),
    val updatedAtMs: Long = 0L,
    val syncPending: Boolean = false
)

data class AuthOnboardingState(
    val hasShownPostFirstCatchPrompt: Boolean = false,
    val hasEverSignedIn: Boolean = false,
    val lastSignedInUid: String? = null
)

class LocalPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val localShortcutStateFlow: Flow<LocalShortcutPreferencesState> = dataStore.data.map { prefs ->
        val rawPinned = prefs[KEY_PINNED_SHORTCUTS]
        val pinnedKeys = if (rawPinned != null) {
            runCatching { json.decodeFromString<List<String>>(rawPinned) }
                .getOrElse { ShortcutAction.defaultPinnedKeys }
        } else {
            ShortcutAction.defaultPinnedKeys
        }
        val showTips = prefs[KEY_SHOW_SCANNER_TIPS] ?: true
        val autoSave = prefs[KEY_AUTO_SAVE_SCANS] ?: false
        val updatedAtMs = prefs[KEY_PREFS_UPDATED_AT_MS] ?: 0L
        val syncPending = prefs[KEY_PREFS_SYNC_PENDING] ?: false
        val uid = prefs[KEY_LAST_SIGNED_IN_UID].orEmpty()

        LocalShortcutPreferencesState(
            preferences = ShortcutPreferences(
                id = "shortcuts",
                userId = uid,
                pinnedShortcuts = pinnedKeys.take(6),
                showScannerTips = showTips,
                autoSaveScans = autoSave
            ),
            updatedAtMs = updatedAtMs,
            syncPending = syncPending
        )
    }

    val shortcutPrefsFlow: Flow<ShortcutPreferences> = localShortcutStateFlow.map { it.preferences }

    val onboardingStateFlow: Flow<AuthOnboardingState> = dataStore.data.map { prefs ->
        AuthOnboardingState(
            hasShownPostFirstCatchPrompt = prefs[KEY_HAS_SHOWN_FIRST_CATCH_PROMPT] ?: false,
            hasEverSignedIn = prefs[KEY_HAS_EVER_SIGNED_IN] ?: false,
            lastSignedInUid = prefs[KEY_LAST_SIGNED_IN_UID]
        )
    }

    suspend fun updateShortcutPreferences(
        pinnedKeys: List<String>,
        showScannerTips: Boolean,
        autoSaveScans: Boolean,
        markSyncPending: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_PINNED_SHORTCUTS] = json.encodeToString(pinnedKeys.take(6))
            prefs[KEY_SHOW_SCANNER_TIPS] = showScannerTips
            prefs[KEY_AUTO_SAVE_SCANS] = autoSaveScans
            prefs[KEY_PREFS_UPDATED_AT_MS] = nowMs
            prefs[KEY_PREFS_SYNC_PENDING] = markSyncPending
        }
    }

    suspend fun markScannerTipsDismissed(
        markSyncPending: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_SHOW_SCANNER_TIPS] = false
            prefs[KEY_PREFS_UPDATED_AT_MS] = nowMs
            prefs[KEY_PREFS_SYNC_PENDING] = markSyncPending
        }
    }

    suspend fun applyRemotePreferencesIfNotPending(remote: ShortcutPreferences) {
        dataStore.edit { prefs ->
            val syncPending = prefs[KEY_PREFS_SYNC_PENDING] ?: false
            if (!syncPending) {
                prefs[KEY_PINNED_SHORTCUTS] = json.encodeToString(remote.pinnedShortcuts.take(6))
                prefs[KEY_SHOW_SCANNER_TIPS] = remote.showScannerTips
                prefs[KEY_AUTO_SAVE_SCANS] = remote.autoSaveScans
                prefs[KEY_PREFS_UPDATED_AT_MS] = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                prefs[KEY_PREFS_SYNC_PENDING] = false
            }
        }
    }

    suspend fun markPreferencesSynced() {
        dataStore.edit { prefs ->
            prefs[KEY_PREFS_SYNC_PENDING] = false
        }
    }

    suspend fun markPostFirstCatchPromptShown() {
        dataStore.edit { prefs ->
            prefs[KEY_HAS_SHOWN_FIRST_CATCH_PROMPT] = true
        }
    }

    suspend fun recordSignedInAccount(uid: String) {
        dataStore.edit { prefs ->
            prefs[KEY_HAS_EVER_SIGNED_IN] = true
            prefs[KEY_LAST_SIGNED_IN_UID] = uid
        }
    }

    suspend fun clearSignedOutSessionState() {
        dataStore.edit { prefs ->
            if (prefs[KEY_LAST_SIGNED_IN_UID] != null || (prefs[KEY_HAS_EVER_SIGNED_IN] == true)) {
                prefs[KEY_PREFS_SYNC_PENDING] = false
            }
            prefs[KEY_HAS_EVER_SIGNED_IN] = false
            prefs.remove(KEY_LAST_SIGNED_IN_UID)
        }
    }

    companion object {
        private const val DATASTORE_FILE_NAME = "wilddex_preferences"

        private val KEY_PINNED_SHORTCUTS = stringPreferencesKey("pinned_shortcuts_json")
        private val KEY_SHOW_SCANNER_TIPS = booleanPreferencesKey("show_scanner_tips")
        private val KEY_AUTO_SAVE_SCANS = booleanPreferencesKey("auto_save_scans")
        private val KEY_PREFS_UPDATED_AT_MS = longPreferencesKey("prefs_updated_at_ms")
        private val KEY_PREFS_SYNC_PENDING = booleanPreferencesKey("prefs_sync_pending")
        private val KEY_HAS_SHOWN_FIRST_CATCH_PROMPT = booleanPreferencesKey("has_shown_first_catch_signin_prompt")
        private val KEY_HAS_EVER_SIGNED_IN = booleanPreferencesKey("has_ever_signed_in")
        private val KEY_LAST_SIGNED_IN_UID = stringPreferencesKey("last_signed_in_uid")

        @Volatile
        private var instance: LocalPreferencesStore? = null

        fun getInstance(context: Context): LocalPreferencesStore =
            instance ?: synchronized(this) {
                instance ?: LocalPreferencesStore(
                    dataStore = PreferenceDataStoreFactory.create(
                        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                        produceFile = { context.applicationContext.preferencesDataStoreFile(DATASTORE_FILE_NAME) }
                    )
                ).also { instance = it }
            }
    }
}
