package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.models.Lore
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.google.firebase.Timestamp

@Entity(
    tableName = "sightings",
    indices = [
        Index(value = ["ownerUid", "syncState"]),
        Index(value = ["capturedAtMs"])
    ]
)
data class LocalSightingEntity(
    @PrimaryKey val localId: String,
    val ownerUid: String?,
    val syncState: LocalSyncState,
    val speciesKey: String,
    val commonName: String,
    val scientificName: String,
    val rarity: String,
    val habitat: String,
    val diet: String,
    val shortDescription: String,
    val abilitiesJson: String,
    val movesJson: String,
    val loreScientific: String,
    val loreFolklore: String,
    val lorePoetic: String,
    val favorite: Boolean,
    val sourceType: String,
    val aiSource: String?,
    val confidenceScore: Double?,
    val drawableKey: String?,
    val photoUri: String?,
    val capturedAtMs: Long,
    val updatedAtMs: Long,
    val lastSyncError: String? = null,
    val identificationDetailsJson: String? = null
) {
    fun toSpeciesEntry(converters: WildDexRoomConverters = CONVERTERS): SpeciesEntry = SpeciesEntry(
        id = localId,
        userId = ownerUid.orEmpty(),
        speciesKey = speciesKey,
        commonName = commonName,
        scientificName = scientificName,
        rarity = Rarity.fromRaw(rarity).name,
        habitat = habitat,
        diet = diet,
        shortDescription = shortDescription,
        abilities = converters.decodeAbilities(abilitiesJson),
        moves = converters.decodeMoves(movesJson),
        lore = Lore(
            scientific = loreScientific,
            folklore = loreFolklore,
            poetic = lorePoetic
        ),
        favorite = favorite,
        sourceType = sourceType,
        aiSource = aiSource,
        confidenceScore = confidenceScore,
        drawableKey = drawableKey,
        photoUri = photoUri,
        photoData = null,
        capturedAt = epochMsToTimestamp(capturedAtMs),
        createdAt = epochMsToTimestamp(capturedAtMs),
        updatedAt = epochMsToTimestamp(updatedAtMs),
        identificationDetails = converters.decodeIdentificationDetails(identificationDetailsJson)
    )

    companion object {
        private val CONVERTERS = WildDexRoomConverters()

        fun fromSpeciesEntry(
            entry: SpeciesEntry,
            localId: String,
            ownerUid: String?,
            syncState: LocalSyncState,
            capturedAtMs: Long,
            updatedAtMs: Long,
            photoUriOverride: String? = entry.photoUri,
            converters: WildDexRoomConverters = CONVERTERS
        ): LocalSightingEntity = LocalSightingEntity(
            localId = localId,
            ownerUid = ownerUid,
            syncState = syncState,
            speciesKey = entry.speciesKey.ifBlank { "wild_creature" }.take(80),
            commonName = entry.commonName.ifBlank { "Mystery Creature" }.take(80),
            scientificName = entry.scientificName.ifBlank { "Species unknown" }.take(100),
            rarity = Rarity.fromRaw(entry.rarity).name,
            habitat = entry.habitat.ifBlank { "Outdoors" }.take(160),
            diet = entry.diet.ifBlank { "Varied" }.take(80),
            shortDescription = entry.shortDescription.ifBlank { "Spotted in the wild." }.take(500),
            abilitiesJson = converters.encodeAbilities(entry.abilities.take(6)),
            movesJson = converters.encodeMoves(entry.moves.take(6)),
            loreScientific = entry.lore.scientific.ifBlank { "Observe quietly in its natural home." }.take(1000),
            loreFolklore = entry.lore.folklore.ifBlank { "Stories celebrate its clever ways in the wild." }.take(1000),
            lorePoetic = entry.lore.poetic.ifBlank { "A living spark moving through sunlit wilds." }.take(1000),
            favorite = entry.favorite,
            sourceType = if (entry.sourceType == "scanned") "scanned" else "sample",
            aiSource = entry.aiSource,
            confidenceScore = entry.confidenceScore?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0),
            drawableKey = entry.drawableKey?.take(80)?.takeIf { it.isNotBlank() },
            photoUri = photoUriOverride?.take(500)?.takeIf { it.isNotBlank() },
            capturedAtMs = capturedAtMs,
            updatedAtMs = updatedAtMs,
            identificationDetailsJson = converters.encodeIdentificationDetails(entry.identificationDetails)
        )

        internal fun epochMsToTimestamp(epochMs: Long): Timestamp {
            val safeMs = epochMs.coerceAtLeast(0L)
            val seconds = safeMs / 1000L
            val nanos = ((safeMs % 1000L) * 1_000_000L).toInt()
            return Timestamp(seconds, nanos)
        }
    }
}
