package com.example.data.models

import androidx.annotation.Keep
import com.example.data.ai.OfflineVisionModel
import com.example.data.dex.DexProfiles
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class Rarity(val displayLabel: String) {
    COMMON("Common"),
    UNCOMMON("Uncommon"),
    RARE("Rare"),
    LEGENDARY("Legendary");

    companion object {
        fun fromRaw(raw: String): Rarity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMMON
    }
}

enum class AiEngineSource(
    val storageKey: String,
    val badgeLabel: String,
    val detailLabel: String,
    val isOfflineClassifier: Boolean = false
) {
    OBSERVER(
        storageKey = "OBSERVER",
        badgeLabel = "Observer",
        detailLabel = "Observer",
        isOfflineClassifier = true
    ),
    SCOUT(
        storageKey = "SCOUT",
        badgeLabel = "Scout",
        detailLabel = "Scout Vision Pack",
        isOfflineClassifier = true
    ),
    RANGER(
        storageKey = "RANGER",
        badgeLabel = "Ranger",
        detailLabel = "Ranger Vision Pack",
        isOfflineClassifier = true
    ),
    GEMMA_LOCAL(
        storageKey = "GEMMA_LOCAL",
        badgeLabel = "Offline Dex",
        detailLabel = "Offline Dex (On-Device)",
        isOfflineClassifier = true
    ),
    GEMINI_NANO(
        storageKey = "GEMINI_NANO",
        badgeLabel = "Gemini",
        detailLabel = "Gemini"
    ),
    GEMINI_CLOUD(
        storageKey = "GEMINI_CLOUD",
        badgeLabel = "Gemini",
        detailLabel = "Gemini"
    ),
    SAMPLE(
        storageKey = "SAMPLE",
        badgeLabel = "Starter Sample",
        detailLabel = "Starter Discovery"
    );

    companion object {
        fun fromRaw(raw: String?): AiEngineSource? =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) }

        fun fromVisionModel(model: OfflineVisionModel): AiEngineSource = when (model) {
            OfflineVisionModel.OBSERVER -> OBSERVER
            OfflineVisionModel.SCOUT_LITE0 -> SCOUT
            OfflineVisionModel.RANGER_LITE2 -> RANGER
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Ability(
    val name: String = "",
    val level: Float = 0.5f
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.take(60),
        "level" to level.coerceIn(0f, 1f).toDouble()
    )
}

@Keep
@IgnoreExtraProperties
data class Move(
    val name: String = "",
    val type: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.take(60),
        "type" to type.take(40)
    )
}

@Keep
@IgnoreExtraProperties
data class Lore(
    val scientific: String = "",
    val folklore: String = "",
    val poetic: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "scientific" to scientific.ifBlank { "Observe quietly in its natural home." }.take(1000),
        "folklore" to folklore.ifBlank { "Stories celebrate its clever ways in the wild." }.take(1000),
        "poetic" to poetic.ifBlank { "A living spark moving through sunlit wilds." }.take(1000)
    )
}

@Keep
@IgnoreExtraProperties
data class SpeciesEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val speciesKey: String = "",
    val commonName: String = "",
    val scientificName: String = "",
    val rarity: String = Rarity.COMMON.name,
    val habitat: String = "",
    val diet: String = "",
    val shortDescription: String = "",
    val abilities: List<Ability> = emptyList(),
    val moves: List<Move> = emptyList(),
    val lore: Lore = Lore(),
    val favorite: Boolean = false,
    val sourceType: String = "sample",
    val aiSource: String? = null,
    val confidenceScore: Double? = null,
    val drawableKey: String? = null,
    val photoUri: String? = null,
    val photoData: String? = null,
    val capturedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val identificationDetails: IdentificationDetails? = null
) {
    val rarityTier: Rarity
        get() = DexProfiles.forEntry(this)?.rarity ?: Rarity.fromRaw(rarity)

    val displayHabitat: String
        get() = DexProfiles.forEntry(this)?.habitat ?: habitat

    val displayDiet: String
        get() = DexProfiles.forEntry(this)?.diet ?: diet

    val engineSource: AiEngineSource?
        get() = AiEngineSource.fromRaw(aiSource)

    fun toCreateMap(ownerUid: String, capturedAtTimestamp: Timestamp? = null): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to ownerUid,
            "speciesKey" to speciesKey.ifBlank { "wild_creature" }.take(80),
            "commonName" to commonName.ifBlank { "Mystery Creature" }.take(80),
            "scientificName" to scientificName.ifBlank { "Species unknown" }.take(100),
            "rarity" to Rarity.fromRaw(rarity).name,
            "habitat" to habitat.ifBlank { "Outdoors" }.take(160),
            "diet" to diet.ifBlank { "Varied" }.take(80),
            "shortDescription" to shortDescription.ifBlank { "Spotted in the wild." }.take(500),
            "abilities" to abilities.take(6).map { it.toMap() },
            "moves" to moves.take(6).map { it.toMap() },
            "lore" to lore.toMap(),
            "favorite" to favorite,
            "sourceType" to if (sourceType == "scanned") "scanned" else "sample",
            "aiSource" to AiEngineSource.fromRaw(aiSource)?.storageKey,
            "confidenceScore" to confidenceScore?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0),
            "drawableKey" to drawableKey?.take(80)?.takeIf { it.isNotBlank() },
            "photoUri" to photoUri?.take(500)?.takeIf { it.isNotBlank() },
            "photoData" to photoData?.take(200_000)?.takeIf { it.isNotBlank() },
            "capturedAt" to (capturedAtTimestamp ?: capturedAt),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
            "identificationDetails" to identificationDetails?.toMap()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

private val LEGACY_CLUE_PERCENT_REGEX = Regex("""Field cues matched .+\((\d{1,3})%\)""")

fun SpeciesEntry.resolveOfflineConfidence(): OfflineConfidenceEvaluation? {
    if (engineSource?.isOfflineClassifier != true) return null
    confidenceScore?.takeIf { it.isFinite() }?.let { score ->
        return OfflineConfidencePolicy.evaluate(score)
    }
    val legacyPercent = LEGACY_CLUE_PERCENT_REGEX.find(shortDescription)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.takeIf { it in 0..100 }
        ?: return null
    return OfflineConfidencePolicy.evaluate(legacyPercent / 100.0)
}

enum class ShortcutAction(
    val key: String,
    val label: String,
    val description: String
) {
    PICK_PHOTO("PICK_PHOTO", "Quick Scan", "Pick a photo right away"),
    TRY_SAMPLE("TRY_SAMPLE", "Sample Creature", "Meet a starter animal"),
    FAVORITES("FAVORITES", "Favorites", "Open your favorite creatures"),
    FILTER_RARE("FILTER_RARE", "Rare & Legends", "Browse Rare and Legendary finds"),
    GUIDE("GUIDE", "Field Guide", "Search tips and help");

    companion object {
        val defaultPinnedKeys: List<String> = listOf(
            PICK_PHOTO.key,
            TRY_SAMPLE.key,
            FAVORITES.key,
            GUIDE.key
        )

        fun fromKey(key: String): ShortcutAction? =
            entries.firstOrNull { it.key == key }
    }
}

@Keep
@IgnoreExtraProperties
data class ShortcutPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pinnedShortcuts: List<String> = ShortcutAction.defaultPinnedKeys,
    val showScannerTips: Boolean = true,
    val autoSaveScans: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "pinnedShortcuts" to pinnedShortcuts.take(6),
        "showScannerTips" to showScannerTips,
        "autoSaveScans" to autoSaveScans,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
