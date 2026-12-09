package com.example.data.sync

import android.content.Context
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalSightingEntity
import com.example.data.local.LocalSightingsStore
import com.example.data.local.LocalSyncState
import com.example.data.models.SpeciesEntry
import com.example.util.CapturedPhotoStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SyncStatus {
    data object SignedOut : SyncStatus
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Synced(val lastSyncedAtMs: Long) : SyncStatus
    data class Error(val message: String) : SyncStatus
}

class SyncCoordinator(
    private val localSightingsStore: LocalSightingsStore,
    private val localPreferencesStore: LocalPreferencesStore,
    private val cloudGateway: CloudSyncGateway,
    private val appContext: Context?,
    private val scope: CoroutineScope,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.SignedOut)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val syncMutex = Mutex()
    private var activeSessionUid: String? = null
    private var sessionJob: Job? = null

    fun setActiveAccount(uid: String?, forceRestart: Boolean = false) {
        val nextUid = uid?.takeIf { it.isNotBlank() }
        if (!forceRestart && nextUid == activeSessionUid && (nextUid == null || sessionJob?.isActive == true)) {
            return
        }
        sessionJob?.cancel()
        sessionJob = null
        activeSessionUid = nextUid
        if (nextUid == null) {
            _syncStatus.value = SyncStatus.SignedOut
            return
        }
        _syncStatus.value = SyncStatus.Idle
        sessionJob = scope.launch {
            try {
                syncMutex.withLock {
                    if (activeSessionUid == nextUid && isActive) {
                        pushPendingAndSyncPrefsLocked(nextUid)
                    }
                }
                cloudGateway.observeRemoteCreatures(nextUid).collect { remoteEntries ->
                    if (activeSessionUid != nextUid || !isActive) return@collect
                    syncMutex.withLock {
                        if (activeSessionUid == nextUid && isActive) {
                            reconcileAndPushLocked(nextUid, remoteEntries)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeSessionUid == nextUid) {
                    _syncStatus.value = SyncStatus.Error(
                        e.message ?: "Unable to sync your sightings right now."
                    )
                }
            }
        }
    }

    fun requestSync(uid: String?) {
        val targetUid = uid?.takeIf { it.isNotBlank() } ?: return
        if (activeSessionUid != targetUid) return
        if (sessionJob == null || sessionJob?.isActive != true) {
            setActiveAccount(targetUid, forceRestart = true)
            return
        }
        scope.launch {
            syncPendingNow(targetUid)
        }
    }

    suspend fun syncPendingNow(uid: String): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("UID required for sync"))
        return try {
            syncMutex.withLock {
                if (activeSessionUid != null && activeSessionUid != uid) {
                    return@withLock Result.failure(IllegalStateException("Active account changed during sync"))
                }
                pushPendingAndSyncPrefsLocked(uid)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reconcileAndSyncNow(uid: String, remoteEntries: List<SpeciesEntry>): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("UID required for sync"))
        return try {
            syncMutex.withLock {
                reconcileAndPushLocked(uid, remoteEntries)
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun reconcileAndPushLocked(
        uid: String,
        remoteEntries: List<SpeciesEntry>
    ) {
        val photoUrisById = resolveOrMaterializeLocalPhotos(uid, remoteEntries)
        localSightingsStore.reconcileRemoteEntries(
            uid = uid,
            remoteEntries = remoteEntries,
            localPhotoUrisById = photoUrisById
        )
        pushPendingAndSyncPrefsLocked(uid)
    }

    private suspend fun pushPendingAndSyncPrefsLocked(uid: String): Result<Unit> {
        _syncStatus.value = SyncStatus.Syncing

        // 1. Claim unowned guest sightings (`ownerUid == null && syncState == LOCAL_ONLY`)
        localSightingsStore.claimGuestSightings(uid, nowMs = nowProvider())

        // 2. Push pending local creates/updates/deletes deterministically by capture timestamp
        val pending = localSightingsStore.getPendingSyncForOwner(uid)
            .sortedBy { it.capturedAtMs }

        var failureCount = 0
        var firstError: Throwable? = null

        for (entity in pending) {
            if (activeSessionUid != null && activeSessionUid != uid) {
                return Result.failure(IllegalStateException("Account changed mid-sync"))
            }
            val pushResult = pushSingleEntity(uid, entity)
            pushResult.fold(
                onSuccess = {
                    localSightingsStore.markSynced(entity.localId, uid, nowMs = nowProvider())
                },
                onFailure = { err ->
                    failureCount++
                    if (firstError == null) firstError = err
                    localSightingsStore.markSyncError(
                        localId = entity.localId,
                        errorMessage = err.message ?: "Cloud sync failed"
                    )
                }
            )
        }

        // 3. Sync preferences (push pending local prefs or fetch cloud prefs)
        val localPrefsState = localPreferencesStore.localShortcutStateFlow.first()
        if (localPrefsState.syncPending) {
            cloudGateway.upsertPreferences(uid, localPrefsState.preferences).fold(
                onSuccess = {
                    localPreferencesStore.markPreferencesSynced()
                },
                onFailure = { err ->
                    failureCount++
                    if (firstError == null) firstError = err
                }
            )
        } else {
            cloudGateway.fetchRemotePreferences(uid).onSuccess { remotePrefs ->
                if (remotePrefs != null) {
                    localPreferencesStore.applyRemotePreferencesIfNotPending(remotePrefs)
                }
            }
        }

        return if (failureCount > 0) {
            val err = firstError ?: IllegalStateException("One or more items failed to sync.")
            if (activeSessionUid == uid || activeSessionUid == null) {
                _syncStatus.value = SyncStatus.Error(err.message ?: "Sync failed")
            }
            Result.failure(err)
        } else {
            if (activeSessionUid == uid || activeSessionUid == null) {
                _syncStatus.value = SyncStatus.Synced(nowProvider())
            }
            Result.success(Unit)
        }
    }

    private suspend fun pushSingleEntity(
        uid: String,
        entity: LocalSightingEntity
    ): Result<Unit> = when (entity.syncState) {
        LocalSyncState.SYNCED -> Result.success(Unit)
        LocalSyncState.LOCAL_ONLY,
        LocalSyncState.PENDING_CREATE -> pushCreateWithLazyPhoto(uid, entity)
        LocalSyncState.PENDING_UPDATE -> {
            val updateResult = cloudGateway.pushUpdate(
                uid = uid,
                creatureId = entity.localId,
                commonName = entity.commonName,
                favorite = entity.favorite
            )
            val err = updateResult.exceptionOrNull()
            if (err is SyncPushException && err.kind == SyncPushFailureKind.NOT_FOUND) {
                pushCreateWithLazyPhoto(uid, entity)
            } else {
                updateResult
            }
        }
        LocalSyncState.PENDING_DELETE -> cloudGateway.pushDelete(
            uid = uid,
            creatureId = entity.localId
        )
    }

    private suspend fun pushCreateWithLazyPhoto(
        uid: String,
        entity: LocalSightingEntity
    ): Result<Unit> {
        val photoData = if (!entity.photoUri.isNullOrBlank()) {
            CapturedPhotoStore.encodeCloudBase64FromLocalUri(entity.photoUri)
        } else {
            null
        }
        val safeCaptureMs = minOf(entity.capturedAtMs, nowProvider() - CLOCK_SKEW_BUFFER_MS)
        val captureTimestamp = LocalSightingEntity.epochMsToTimestamp(safeCaptureMs)
        val entry = entity.toSpeciesEntry().copy(
            photoData = photoData,
            capturedAt = captureTimestamp
        )
        return cloudGateway.pushCreate(
            uid = uid,
            creatureId = entity.localId,
            entry = entry,
            capturedAt = captureTimestamp
        )
    }

    private suspend fun resolveOrMaterializeLocalPhotos(
        uid: String,
        remoteEntries: List<SpeciesEntry>
    ): Map<String, String?> {
        val existingUris = localSightingsStore.getExistingPhotoUrisForOwner(uid)
        val context = appContext
        val resolved = HashMap<String, String?>(remoteEntries.size)
        for (remote in remoteEntries) {
            val id = remote.id.takeIf { it.isNotBlank() } ?: continue
            val candidateUri = existingUris[id] ?: remote.photoUri
            if (CapturedPhotoStore.resolveLocalPhotoFile(candidateUri) != null) {
                resolved[id] = candidateUri
            } else if (context != null && !remote.photoData.isNullOrBlank()) {
                val materialized = CapturedPhotoStore.materializeCloudPhotoToLocalFile(
                    context = context,
                    photoData = remote.photoData
                )
                if (materialized != null) {
                    resolved[id] = materialized
                }
            }
        }
        return resolved
    }

    companion object {
        private const val CLOCK_SKEW_BUFFER_MS = 1_000L
    }
}
