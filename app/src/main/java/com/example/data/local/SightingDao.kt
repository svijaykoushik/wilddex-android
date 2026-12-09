package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SightingDao {

    @Query(
        "SELECT * FROM sightings " +
            "WHERE ownerUid IS NULL AND syncState != 'PENDING_DELETE' " +
            "ORDER BY capturedAtMs DESC"
    )
    fun observeGuestSightings(): Flow<List<LocalSightingEntity>>

    @Query(
        "SELECT * FROM sightings " +
            "WHERE (ownerUid = :uid OR ownerUid IS NULL) AND syncState != 'PENDING_DELETE' " +
            "ORDER BY capturedAtMs DESC"
    )
    fun observeUserSightings(uid: String): Flow<List<LocalSightingEntity>>

    @Query("SELECT * FROM sightings WHERE localId = :localId LIMIT 1")
    suspend fun getById(localId: String): LocalSightingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalSightingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalSightingEntity>)

    @Query("SELECT * FROM sightings WHERE ownerUid IS NULL AND syncState = 'LOCAL_ONLY'")
    suspend fun getGuestClaimableSightings(): List<LocalSightingEntity>

    @Query("SELECT * FROM sightings WHERE ownerUid = :uid AND syncState != 'SYNCED'")
    suspend fun getPendingSyncForOwner(uid: String): List<LocalSightingEntity>

    @Query("SELECT * FROM sightings WHERE ownerUid = :uid")
    suspend fun getAllForOwner(uid: String): List<LocalSightingEntity>

    @Query("DELETE FROM sightings WHERE localId = :localId")
    suspend fun deleteById(localId: String)

    @Query(
        "SELECT COUNT(*) FROM sightings " +
            "WHERE ownerUid IS NULL AND syncState != 'PENDING_DELETE'"
    )
    suspend fun countVisibleGuestSightings(): Int

    @Query(
        "SELECT COUNT(*) FROM sightings " +
            "WHERE (ownerUid = :uid OR ownerUid IS NULL) AND syncState != 'PENDING_DELETE'"
    )
    suspend fun countVisibleUserSightings(uid: String): Int
}
