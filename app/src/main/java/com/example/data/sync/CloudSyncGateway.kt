package com.example.data.sync

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

enum class SyncPushFailureKind {
    NOT_FOUND,
    RETRYABLE,
    FATAL
}

class SyncPushException(
    val kind: SyncPushFailureKind,
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause)

interface CloudSyncGateway {
    fun observeRemoteCreatures(uid: String): Flow<List<SpeciesEntry>>

    suspend fun pushCreate(
        uid: String,
        creatureId: String,
        entry: SpeciesEntry,
        capturedAt: Timestamp?
    ): Result<Unit>

    suspend fun pushUpdate(
        uid: String,
        creatureId: String,
        commonName: String,
        favorite: Boolean
    ): Result<Unit>

    suspend fun pushDelete(
        uid: String,
        creatureId: String
    ): Result<Unit>

    suspend fun fetchRemotePreferences(uid: String): Result<ShortcutPreferences?>

    suspend fun upsertPreferences(
        uid: String,
        prefs: ShortcutPreferences
    ): Result<Unit>
}

class FirestoreWildDexGateway(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : CloudSyncGateway {

    override fun observeRemoteCreatures(uid: String): Flow<List<SpeciesEntry>> = callbackFlow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            close(IllegalStateException("Authenticated session required for creatures sync."))
            return@callbackFlow
        }
        val path = "users/$uid/creatures"
        val registration = firestore.collection("users")
            .document(uid)
            .collection("creatures")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val entries = snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                SpeciesEntry::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }
                    trySend(entries)
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun pushCreate(
        uid: String,
        creatureId: String,
        entry: SpeciesEntry,
        capturedAt: Timestamp?
    ): Result<Unit> {
        val path = "users/$uid/creatures/$creatureId"
        return try {
            requireMatchingAuth(uid)
            val docRef = firestore.collection("users")
                .document(uid)
                .collection("creatures")
                .document(creatureId)
            val payload = entry.toCreateMap(uid, capturedAt)
            try {
                docRef.set(payload).await()
                Result.success(Unit)
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Retry-after-commit guard: if doc already exists on server for this user,
                    // update mutable fields instead of re-sending create map with new serverTimestamp createdAt.
                    val existing = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
                    if (existing != null && existing.exists() && existing.getString("userId") == uid) {
                        val safeName = entry.commonName.ifBlank { "Mystery Creature" }.take(80)
                        if (existing.getString("commonName") != safeName ||
                            existing.getBoolean("favorite") != entry.favorite
                        ) {
                            docRef.update(
                                mapOf(
                                    "commonName" to safeName,
                                    "favorite" to entry.favorite,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        return Result.success(Unit)
                    }
                }
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun pushUpdate(
        uid: String,
        creatureId: String,
        commonName: String,
        favorite: Boolean
    ): Result<Unit> {
        val path = "users/$uid/creatures/$creatureId"
        return try {
            requireMatchingAuth(uid)
            val trimmed = commonName.trim().take(80)
            require(trimmed.isNotEmpty()) { "Creature name cannot be empty." }
            firestore.collection("users")
                .document(uid)
                .collection("creatures")
                .document(creatureId)
                .update(
                    mapOf(
                        "commonName" to trimmed,
                        "favorite" to favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                Result.failure(
                    SyncPushException(
                        kind = SyncPushFailureKind.NOT_FOUND,
                        message = "Remote document $creatureId does not exist yet.",
                        cause = e
                    )
                )
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun pushDelete(
        uid: String,
        creatureId: String
    ): Result<Unit> {
        val path = "users/$uid/creatures/$creatureId"
        return try {
            requireMatchingAuth(uid)
            firestore.collection("users")
                .document(uid)
                .collection("creatures")
                .document(creatureId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun fetchRemotePreferences(uid: String): Result<ShortcutPreferences?> {
        val path = "users/$uid/preferences/$SHORTCUT_PREF_DOC_ID"
        return try {
            requireMatchingAuth(uid)
            val snap = firestore.collection("users")
                .document(uid)
                .collection("preferences")
                .document(SHORTCUT_PREF_DOC_ID)
                .get()
                .await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    snap.toObject(
                        ShortcutPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertPreferences(
        uid: String,
        prefs: ShortcutPreferences
    ): Result<Unit> {
        val path = "users/$uid/preferences/$SHORTCUT_PREF_DOC_ID"
        return try {
            requireMatchingAuth(uid)
            val docRef = firestore.collection("users")
                .document(uid)
                .collection("preferences")
                .document(SHORTCUT_PREF_DOC_ID)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(prefs.toCreateMap(uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "pinnedShortcuts" to prefs.pinnedShortcuts.take(6),
                        "showScannerTips" to prefs.showScannerTips,
                        "autoSaveScans" to prefs.autoSaveScans,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun requireMatchingAuth(uid: String) {
        val currentUid = auth.currentUser?.uid
        if (uid.isBlank() || currentUid != uid) {
            throw IllegalStateException("Authenticated session does not match $uid")
        }
    }

    companion object {
        private const val SHORTCUT_PREF_DOC_ID = "shortcuts"
    }
}
