package com.example.data.classification

data class ModelPredictionInput(
    val index: Int? = null,
    val rawLabel: String,
    val score: Float
)

enum class MappingResolutionMethod {
    INDEX,
    STRING_FALLBACK,
    UNAVAILABLE
}

enum class MappingTargetKind {
    TAXON,
    COMPOSITE_SPLIT,
    ATTRIBUTE,
    EXCLUDED,
    UNMAPPED
}

data class PredictionTrace(
    val rawIndex: Int?,
    val rawLabel: String,
    val score: Float,
    val mappingId: String?,
    val method: MappingResolutionMethod,
    val targetKind: MappingTargetKind,
    val resolvedTargetIds: List<String>,
    val exclusionCategory: String? = null,
    val exclusionReason: String? = null
)

data class ResolutionDiagnostics(
    val datasetVersion: String,
    val specVersion: String,
    val datasetSha256: String,
    val sourceId: String,
    val policyName: String,
    val strategy: String,
    val lcaRolledUpFrom: List<String> = emptyList(),
    val compositeSplitResolvedFrom: String? = null,
    val excludedPredictionCount: Int = 0,
    val stringFallbackUsed: Boolean = false,
    val matchedAttributes: List<String> = emptyList(),
    val traces: List<PredictionTrace> = emptyList()
)

sealed interface TaxonomicResolutionResult {
    val supportingClues: List<String>
    val attributes: List<NonTaxonomicAttribute>
    val diagnostics: ResolutionDiagnostics

    data class Accepted(
        val node: ClassificationNode,
        val confidence: Float,
        val reason: String,
        override val supportingClues: List<String>,
        override val attributes: List<NonTaxonomicAttribute>,
        override val diagnostics: ResolutionDiagnostics
    ) : TaxonomicResolutionResult

    data class LowConfidence(
        val bestCandidate: ClassificationNode?,
        val bestScore: Float?,
        val reason: String,
        override val supportingClues: List<String>,
        override val attributes: List<NonTaxonomicAttribute>,
        override val diagnostics: ResolutionDiagnostics
    ) : TaxonomicResolutionResult
}
