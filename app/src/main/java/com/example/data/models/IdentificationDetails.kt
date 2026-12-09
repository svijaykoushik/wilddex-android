package com.example.data.models

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A single raw prediction produced directly by an identification model.
 * [score] always reflects the unmodified model output in [0.0, 1.0].
 */
@Keep
@IgnoreExtraProperties
@Serializable
data class IdentificationCandidate(
    val rawLabel: String = "",
    val score: Double = 0.0,
    val role: String = ROLE_CANDIDATE
) {
    fun toMap(): Map<String, Any> = mapOf(
        "rawLabel" to rawLabel.ifBlank { "Unknown" }.take(160),
        "score" to (score.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0),
        "role" to role.ifBlank { ROLE_CANDIDATE }.take(40)
    )

    companion object {
        const val ROLE_SELECTED = "selected"
        const val ROLE_ROLLED_UP = "rolled_up"
        const val ROLE_SUPPORTING = "supporting"
        const val ROLE_ATTRIBUTE = "attribute"
        const val ROLE_EXCLUDED = "excluded"
        const val ROLE_UNMAPPED = "unmapped"
        const val ROLE_CANDIDATE = "candidate"
    }
}

/**
 * Explains how a model's classification output was interpreted against the WildDex classification index.
 * Kept distinct from raw model inference outputs so index updates or future models stay decoupled.
 */
@Keep
@IgnoreExtraProperties
@Serializable
data class IdentificationMappingDetails(
    val originalClassification: String = "",
    val indexEntryName: String = "",
    val resolvedCommonName: String = "",
    val resolvedScientificName: String = "",
    val mappingRelation: String = "",
    val resolutionSummary: String? = null,
    val taxonomicRank: String? = null,
    val indexDefinition: String? = null,
    val sourceIndexName: String? = null,
    val rolledUpCandidates: List<String> = emptyList(),
    val supportingAttributes: List<String> = emptyList(),
    val ancestorRolledUpConfidence: Double? = null
) {
    fun toMap(): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "originalClassification" to originalClassification.ifBlank { indexEntryName.ifBlank { resolvedCommonName } }.take(300),
            "indexEntryName" to indexEntryName.ifBlank { resolvedCommonName.ifBlank { "Wildlife" } }.take(120),
            "resolvedCommonName" to resolvedCommonName.ifBlank { "Wild Creature" }.take(80),
            "resolvedScientificName" to resolvedScientificName.ifBlank { "Species unknown" }.take(100),
            "mappingRelation" to mappingRelation.ifBlank { "WildDex index match" }.take(80),
            "resolutionSummary" to resolutionSummary?.take(400)?.takeIf { it.isNotBlank() },
            "taxonomicRank" to taxonomicRank?.take(60)?.takeIf { it.isNotBlank() },
            "indexDefinition" to indexDefinition?.take(500)?.takeIf { it.isNotBlank() },
            "sourceIndexName" to sourceIndexName?.take(80)?.takeIf { it.isNotBlank() },
            "rolledUpCandidates" to rolledUpCandidates.take(8).map { it.take(120) }.takeIf { it.isNotEmpty() },
            "supportingAttributes" to supportingAttributes.take(8).map { it.take(60) }.takeIf { it.isNotEmpty() },
            "ancestorRolledUpConfidence" to ancestorRolledUpConfidence?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

/**
 * Optional, versioned provenance describing how a scanned creature was identified.
 * Preserves raw model inference outputs separately from WildDex index mapping.
 */
@Keep
@IgnoreExtraProperties
@Serializable
data class IdentificationDetails(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val modelName: String = "",
    val modelKey: String? = null,
    val topLabel: String? = null,
    val topScore: Double? = null,
    val candidates: List<IdentificationCandidate> = emptyList(),
    val mapping: IdentificationMappingDetails? = null,
    val executionNote: String? = null
) {
    fun toMap(): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "schemaVersion" to schemaVersion.coerceIn(1, 100),
            "modelName" to modelName.ifBlank { "Wildlife Model" }.take(80),
            "modelKey" to modelKey?.take(40)?.takeIf { it.isNotBlank() },
            "topLabel" to topLabel?.take(160)?.takeIf { it.isNotBlank() },
            "topScore" to topScore?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0),
            "candidates" to candidates.take(MAX_CANDIDATES).map { it.toMap() },
            "mapping" to mapping?.toMap(),
            "executionNote" to executionNote?.take(300)?.takeIf { it.isNotBlank() }
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_CANDIDATES = 8

        /**
         * Formats a raw model confidence score in [0.0, 1.0] for display without
         * altering or recalculating the underlying model value.
         */
        fun formatRawScorePercent(score: Double): String {
            val pct = (score.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0) * 100.0
            val roundedTenth = (pct * 10.0).roundToInt() / 10.0
            val nearestInt = roundedTenth.roundToInt()
            return if (abs(roundedTenth - nearestInt) < 0.05) {
                "$nearestInt%"
            } else {
                String.format(Locale.US, "%.1f%%", roundedTenth)
            }
        }
    }
}
