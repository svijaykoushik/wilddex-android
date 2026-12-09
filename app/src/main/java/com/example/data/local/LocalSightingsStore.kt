package com.example.data.local

import androidx.room.withTransaction
import com.example.data.models.SpeciesEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LocalSightingsStore(
    private val database: WildDexDatabase
) {
    private val dao: SightingDao = database.sightingDao()

    fun observeSightings(activeUid: String?): Flow<List<SpeciesEntry>> =
        observeRawSightings(activeUid).map { list ->
            list.map { it.toSpeciesEntry() }
        }

    fun observeRawSightings(activeUid: String?): Flow<List<LocalSightingEntity>> =
        if (activeUid.isNullOrBlank()) {
            dao.observeGuestSightings()
        } else {
            dao.observeUserSightings(activeUid)
        }

    suspend fun getSightingById(localId: String, activeUid: String?): LocalSightingEntity? {
        val row = dao.getById(localId) ?: return null
        if (row.syncState == LocalSyncState.PENDING_DELETE) return null
        return if (isVisibleTo(row, activeUid)) row else null
    }

    suspend fun countVisibleSightings(activeUid: String?): Int =
        if (activeUid.isNullOrBlank()) {
            dao.countVisibleGuestSightings()
        } else {
            dao.countVisibleUserSightings(activeUid)
        }

    suspend fun saveNewSighting(
        entry: SpeciesEntry,
        activeUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): LocalSightingEntity = database.withTransaction {
        val candidateId = entry.id.takeIf { VALID_DOC_ID_REGEX.matches(it) }
        val existing = candidateId?.let { dao.getById(it) }
        val resolvedId = if (candidateId != null && (existing == null || isOwnedOrGuest(existing, activeUid))) {
            candidateId
        } else {
            UUID.randomUUID().toString()
        }

        val capturedAtMs = entry.capturedAt?.toDate()?.time
            ?: entry.createdAt?.toDate()?.time
            ?: nowMs
        val syncState = if (activeUid.isNullOrBlank()) {
            LocalSyncState.LOCAL_ONLY
        } else {
            LocalSyncState.PENDING_CREATE
        }

        val entity = LocalSightingEntity.fromSpeciesEntry(
            entry = entry,
            localId = resolvedId,
            ownerUid = activeUid?.takeIf { it.isNotBlank() },
            syncState = syncState,
            capturedAtMs = capturedAtMs,
            updatedAtMs = nowMs
        )
        dao.upsert(entity)
        entity
    }

    suspend fun toggleFavorite(
        localId: String,
        favorite: Boolean,
        activeUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): LocalSightingEntity? = database.withTransaction {
        val existing = dao.getById(localId) ?: return@withTransaction null
        if (!isVisibleTo(existing, activeUid) || existing.syncState == LocalSyncState.PENDING_DELETE) {
            return@withTransaction null
        }
        val nextSyncState = when (existing.syncState) {
            LocalSyncState.SYNCED -> LocalSyncState.PENDING_UPDATE
            LocalSyncState.LOCAL_ONLY,
            LocalSyncState.PENDING_CREATE,
            LocalSyncState.PENDING_UPDATE -> existing.syncState
            LocalSyncState.PENDING_DELETE -> return@withTransaction null
        }
        val updated = existing.copy(
            favorite = favorite,
            updatedAtMs = nowMs,
            syncState = nextSyncState
        )
        dao.upsert(updated)
        updated
    }

    suspend fun renameSighting(
        localId: String,
        newCommonName: String,
        favorite: Boolean,
        activeUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): LocalSightingEntity? = database.withTransaction {
        val trimmed = newCommonName.trim().take(80)
        if (trimmed.isEmpty()) return@withTransaction null

        val existing = dao.getById(localId) ?: return@withTransaction null
        if (!isVisibleTo(existing, activeUid) || existing.syncState == LocalSyncState.PENDING_DELETE) {
            return@withTransaction null
        }
        val nextSyncState = when (existing.syncState) {
            LocalSyncState.SYNCED -> LocalSyncState.PENDING_UPDATE
            LocalSyncState.LOCAL_ONLY,
            LocalSyncState.PENDING_CREATE,
            LocalSyncState.PENDING_UPDATE -> existing.syncState
            LocalSyncState.PENDING_DELETE -> return@withTransaction null
        }
        val updated = existing.copy(
            commonName = trimmed,
            favorite = favorite,
            updatedAtMs = nowMs,
            syncState = nextSyncState
        )
        dao.upsert(updated)
        updated
    }

    /**
     * Releases a sighting locally without blocking on cloud sync.
     * Returns the pre-release entity snapshot (including prior syncState) so Undo can restore cleanly.
     */
    suspend fun releaseSighting(
        localId: String,
        activeUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): LocalSightingEntity? = database.withTransaction {
        val existing = dao.getById(localId) ?: return@withTransaction null
        if (!isVisibleTo(existing, activeUid) || existing.syncState == LocalSyncState.PENDING_DELETE) {
            return@withTransaction null
        }
        when (existing.syncState) {
            LocalSyncState.LOCAL_ONLY,
            LocalSyncState.PENDING_CREATE -> {
                dao.deleteById(localId)
            }
            LocalSyncState.SYNCED,
            LocalSyncState.PENDING_UPDATE -> {
                dao.upsert(
                    existing.copy(
                        syncState = LocalSyncState.PENDING_DELETE,
                        updatedAtMs = nowMs
                    )
                )
            }
            LocalSyncState.PENDING_DELETE -> return@withTransaction null
        }
        existing
    }

    /**
     * Restores a previously released sighting (Undo Release).
     */
    suspend fun restoreSighting(
        previous: LocalSightingEntity,
        activeUid: String?,
        nowMs: Long = System.currentTimeMillis()
    ): LocalSightingEntity = database.withTransaction {
        val current = dao.getById(previous.localId)
        val restored = if (current != null && current.syncState == LocalSyncState.PENDING_DELETE && isOwnedOrGuest(current, activeUid)) {
            previous.copy(
                ownerUid = activeUid?.takeIf { it.isNotBlank() } ?: previous.ownerUid,
                updatedAtMs = nowMs
            )
        } else {
            val nextState = if (activeUid.isNullOrBlank()) {
                LocalSyncState.LOCAL_ONLY
            } else {
                LocalSyncState.PENDING_CREATE
            }
            previous.copy(
                ownerUid = activeUid?.takeIf { it.isNotBlank() },
                syncState = nextState,
                updatedAtMs = nowMs,
                lastSyncError = null
            )
        }
        dao.upsert(restored)
        restored
    }

    /**
     * Claims all unowned guest sightings (`ownerUid == null && syncState == LOCAL_ONLY`)
     * for [uid] and marks them [LocalSyncState.PENDING_CREATE], preserving original [LocalSightingEntity.capturedAtMs].
     * Never touches records owned by another UID.
     */
    suspend fun claimGuestSightings(
        uid: String,
        nowMs: Long = System.currentTimeMillis()
    ): Int = database.withTransaction {
        require(uid.isNotBlank()) { "Authenticated UID is required to claim guest sightings." }
        val claimable = dao.getGuestClaimableSightings()
        if (claimable.isEmpty()) return@withTransaction 0
        val updated = claimable.map { row ->
            row.copy(
                ownerUid = uid,
                syncState = LocalSyncState.PENDING_CREATE,
                updatedAtMs = nowMs,
                lastSyncError = null
            )
        }
        dao.upsertAll(updated)
        updated.size
    }

    suspend fun getPendingSyncForOwner(uid: String): List<LocalSightingEntity> =
        dao.getPendingSyncForOwner(uid)

    suspend fun markSynced(localId: String, ownerUid: String, nowMs: Long = System.currentTimeMillis()) {
        database.withTransaction {
            val existing = dao.getById(localId) ?: return@withTransaction
            if (existing.ownerUid != ownerUid) return@withTransaction
            if (existing.syncState == LocalSyncState.PENDING_DELETE) {
                dao.deleteById(localId)
            } else {
                dao.upsert(
                    existing.copy(
                        syncState = LocalSyncState.SYNCED,
                        updatedAtMs = nowMs,
                        lastSyncError = null
                    )
                )
            }
        }
    }

    suspend fun markSyncError(localId: String, errorMessage: String?) {
        database.withTransaction {
            val existing = dao.getById(localId) ?: return@withTransaction
            dao.upsert(existing.copy(lastSyncError = errorMessage))
        }
    }

    suspend fun hardDelete(localId: String) {
        dao.deleteById(localId)
    }

    suspend fun getExistingPhotoUrisForOwner(uid: String): Map<String, String?> =
        dao.getAllForOwner(uid).associate { it.localId to it.photoUri }

    /**
     * Reconciles remote Firestore entries for [uid] into local storage without clobbering
     * pending local mutations or other accounts' isolated rows.
     */
    suspend fun reconcileRemoteEntries(
        uid: String,
        remoteEntries: List<SpeciesEntry>,
        localPhotoUrisById: Map<String, String?> = emptyMap()
    ) = database.withTransaction {
        val existingForOwner = dao.getAllForOwner(uid).associateBy { it.localId }
        val remoteById = remoteEntries.filter { it.id.isNotBlank() }.associateBy { it.id }

        val toUpsert = mutableListOf<LocalSightingEntity>()
        for ((remoteId, remoteEntry) in remoteById) {
            val existing = existingForOwner[remoteId]
            if (existing != null && existing.syncState != LocalSyncState.SYNCED) {
                // Local pending create/update/delete takes precedence until pushed
                continue
            }
            val collisionCheck = if (existing == null) dao.getById(remoteId) else null
            if (collisionCheck != null && collisionCheck.ownerUid != uid) {
                // Never overwrite another account's isolated row
                continue
            }
            val capturedAtMs = existing?.capturedAtMs
                ?: remoteEntry.capturedAt?.toDate()?.time
                ?: remoteEntry.createdAt?.toDate()?.time
                ?: System.currentTimeMillis()
            val updatedAtMs = remoteEntry.updatedAt?.toDate()?.time
                ?: existing?.updatedAtMs
                ?: capturedAtMs
            val resolvedPhotoUri = localPhotoUrisById[remoteId]
                ?: existing?.photoUri
                ?: remoteEntry.photoUri
            toUpsert.add(
                LocalSightingEntity.fromSpeciesEntry(
                    entry = remoteEntry,
                    localId = remoteId,
                    ownerUid = uid,
                    syncState = LocalSyncState.SYNCED,
                    capturedAtMs = capturedAtMs,
                    updatedAtMs = updatedAtMs,
                    photoUriOverride = resolvedPhotoUri
                )
            )
        }
        if (toUpsert.isNotEmpty()) {
            dao.upsertAll(toUpsert)
        }

        // Remove local SYNCED rows that were deleted remotely by another device
        for ((localId, localRow) in existingForOwner) {
            if (localRow.syncState == LocalSyncState.SYNCED && localId !in remoteById) {
                dao.deleteById(localId)
            }
        }
    }

    private fun isVisibleTo(row: LocalSightingEntity, activeUid: String?): Boolean =
        if (activeUid.isNullOrBlank()) {
            row.ownerUid == null
        } else {
            row.ownerUid == activeUid || row.ownerUid == null
        }

    private fun isOwnedOrGuest(row: LocalSightingEntity, activeUid: String?): Boolean =
        row.ownerUid == null || (!activeUid.isNullOrBlank() && row.ownerUid == activeUid)

    companion object {
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
