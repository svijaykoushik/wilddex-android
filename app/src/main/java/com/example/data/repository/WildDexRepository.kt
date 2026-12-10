package com.example.data.repository

import android.content.Context
import com.example.data.local.AuthOnboardingState
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingEntity
import com.example.data.local.LocalSightingsStore
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.data.sync.CloudSyncGateway
import com.example.data.sync.SyncCoordinator
import com.example.data.sync.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WildDexRepository(
    private val localSightingsStore: LocalSightingsStore,
    private val localPreferencesStore: LocalPreferencesStore,
    private val cloudGateway: CloudSyncGateway? = null,
    appContext: Context? = null,
    syncScope: CoroutineScope? = null
) {
    private val ownsSyncScope = syncScope == null && cloudGateway != null
    private val effectiveSyncScope: CoroutineScope? = when {
        cloudGateway == null -> null
        syncScope != null -> syncScope
        else -> CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val syncCoordinator: SyncCoordinator? = if (cloudGateway != null && effectiveSyncScope != null) {
        SyncCoordinator(
            localSightingsStore = localSightingsStore,
            localPreferencesStore = localPreferencesStore,
            cloudGateway = cloudGateway,
            appContext = appContext,
            scope = effectiveSyncScope
        )
    } else {
        null
    }

    val syncStatusFlow: StateFlow<SyncStatus> =
        syncCoordinator?.syncStatus ?: MutableStateFlow<SyncStatus>(SyncStatus.SignedOut).asStateFlow()

    val onboardingStateFlow: Flow<AuthOnboardingState> =
        localPreferencesStore.onboardingStateFlow

    fun setActiveAccount(uid: String?, forceRestart: Boolean = false) {
        syncCoordinator?.setActiveAccount(uid, forceRestart = forceRestart)
    }

    fun requestSync(uid: String?) {
        syncCoordinator?.requestSync(uid)
    }

    suspend fun syncPendingNow(uid: String): Result<Unit> =
        syncCoordinator?.syncPendingNow(uid) ?: Result.success(Unit)

    fun close() {
        syncCoordinator?.setActiveAccount(null)
        if (ownsSyncScope) {
            effectiveSyncScope?.cancel()
        }
    }

    fun observeCreatures(activeUid: String?): Flow<List<SpeciesEntry>> =
        localSightingsStore.observeSightings(activeUid)

    fun observeShortcutPreferences(): Flow<ShortcutPreferences> =
        localPreferencesStore.shortcutPrefsFlow

    suspend fun countVisibleSightings(activeUid: String?): Int =
        localSightingsStore.countVisibleSightings(activeUid)

    suspend fun getCreatureById(activeUid: String?, creatureId: String): SpeciesEntry? =
        localSightingsStore.getSightingById(creatureId, activeUid)?.toSpeciesEntry()

    suspend fun saveCreature(activeUid: String?, entry: SpeciesEntry): Result<String> =
        saveCreatureEntry(activeUid, entry).map { it.id }

    suspend fun saveCreatureEntry(activeUid: String?, entry: SpeciesEntry): Result<SpeciesEntry> = try {
        val saved = localSightingsStore.saveNewSighting(entry = entry, activeUid = activeUid)
        syncCoordinator?.requestSync(activeUid)
        Result.success(saved.toSpeciesEntry())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleFavorite(
        activeUid: String?,
        creatureId: String,
        favorite: Boolean
    ): Result<Unit> = try {
        require(creatureId.isNotBlank()) { "Creature ID is required." }
        localSightingsStore.toggleFavorite(
            localId = creatureId,
            favorite = favorite,
            activeUid = activeUid
        ) ?: throw IllegalStateException("Creature $creatureId is not available for the active profile.")
        syncCoordinator?.requestSync(activeUid)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun renameCreature(
        activeUid: String?,
        creatureId: String,
        newCommonName: String,
        favorite: Boolean
    ): Result<Unit> = try {
        require(creatureId.isNotBlank()) { "Creature ID is required." }
        val trimmed = newCommonName.trim().take(80)
        require(trimmed.isNotEmpty()) { "Creature name cannot be empty." }
        localSightingsStore.renameSighting(
            localId = creatureId,
            newCommonName = trimmed,
            favorite = favorite,
            activeUid = activeUid
        ) ?: throw IllegalStateException("Creature $creatureId is not available for the active profile.")
        syncCoordinator?.requestSync(activeUid)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun releaseCreature(
        activeUid: String?,
        creatureId: String
    ): Result<LocalSightingEntity> = try {
        require(creatureId.isNotBlank()) { "Creature ID is required." }
        val released = localSightingsStore.releaseSighting(
            localId = creatureId,
            activeUid = activeUid
        ) ?: throw IllegalStateException("Creature $creatureId is not available for release.")
        syncCoordinator?.requestSync(activeUid)
        Result.success(released)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun restoreReleasedCreature(
        activeUid: String?,
        releasedSnapshot: LocalSightingEntity
    ): Result<LocalSightingEntity> = try {
        val restored = localSightingsStore.restoreSighting(
            previous = releasedSnapshot,
            activeUid = activeUid
        )
        syncCoordinator?.requestSync(activeUid)
        Result.success(restored)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveShortcutPreferences(
        prefs: ShortcutPreferences,
        activeUid: String? = null
    ): Result<Unit> = try {
        localPreferencesStore.updateShortcutPreferences(
            pinnedKeys = prefs.pinnedShortcuts,
            showScannerTips = prefs.showScannerTips,
            autoSaveScans = prefs.autoSaveScans,
            markSyncPending = true
        )
        syncCoordinator?.requestSync(activeUid)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markScannerTipsDismissed(activeUid: String? = null): Result<Unit> = try {
        localPreferencesStore.markScannerTipsDismissed(markSyncPending = true)
        syncCoordinator?.requestSync(activeUid)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun markPostFirstCatchPromptShown() {
        localPreferencesStore.markPostFirstCatchPromptShown()
    }

    suspend fun recordSignedInSession(uid: String) {
        if (uid.isNotBlank()) {
            localPreferencesStore.recordSignedInAccount(uid)
        }
    }

    suspend fun clearSignedOutSessionState() {
        localPreferencesStore.clearSignedOutSessionState()
    }
}
