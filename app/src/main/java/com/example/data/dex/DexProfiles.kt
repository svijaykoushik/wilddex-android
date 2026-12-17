package com.example.data.dex

import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DexAbility(val name: String, val description: String)

@Serializable
data class DexMove(val name: String, val type: String, val description: String)

/** A reviewed, source-based creature profile. Empty strings mean "not known" and are not shown. */
@Serializable
data class DexProfile(
    val nodeId: String? = null,
    val speciesKeys: List<String>,
    val commonName: String,
    val scientificName: String,
    val epithet: String,
    val size: String,
    val weight: String,
    val entry: String,
    val didYouKnow: String,
    val habitat: String,
    val diet: String,
    val rarity: Rarity,
    val conservation: String,
    val lore: String,
    val abilities: List<DexAbility>,
    val moves: List<DexMove>
)

@Serializable
private data class DexProfileFile(val profiles: List<DexProfile>)

/**
 * Profiles shipped with the app (data/wilddex-profiles). They are looked up when a creature is shown,
 * so sightings saved earlier get the current text without any data migration.
 */
object DexProfiles {
    private const val RESOURCE = "/wilddex_profiles.json"

    val all: List<DexProfile> by lazy {
        val stream = requireNotNull(DexProfiles::class.java.getResourceAsStream(RESOURCE)) {
            "Missing packaged creature profiles: $RESOURCE"
        }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        Json { ignoreUnknownKeys = true }.decodeFromString<DexProfileFile>(text).profiles
    }

    private val bySpeciesKey: Map<String, DexProfile> by lazy {
        all.flatMap { profile -> profile.speciesKeys.map { it to profile } }.toMap()
    }

    /** Offline and starter entries only: online AI entries keep the content they were created with. */
    fun forEntry(entry: SpeciesEntry): DexProfile? {
        val source = entry.engineSource ?: return null
        if (!source.isOfflineClassifier && source != AiEngineSource.SAMPLE) return null
        return bySpeciesKey[entry.speciesKey]
    }
}
