package com.example.data.classification

import com.example.data.models.OfflineConfidencePolicy
import kotlin.math.max
import kotlin.math.min

/**
 * Confidence-aware semantic label resolver for ML Kit Image Labeling (`mlkit-image-labeling`).
 *
 * Respects `multilabel_sigmoid` semantics:
 * - Inference runs at 0.20 so weaker labels can persist as supporting evidence.
 * - Classification resolution threshold remains 0.50 (`OfflineConfidencePolicy.ACCEPTED_MIN_SCORE`).
 * - Labels below 0.50 never override a stronger ancestor classification and are never summed.
 * - Non-taxonomic attributes (`Pet`, `Larva`) are tracked as metadata only and never boost taxonomic confidence.
 * - Sparse indices `0..446` (including omitted uncalibrated slots) and excluded mappings are respected strictly.
 */
class MultiLabelSemanticResolver(
    private val index: ClassificationIndex
) {
    private data class ResolvedLabelCandidate(
        val input: ModelPredictionInput,
        val record: SourceMappingRecord,
        val node: ClassificationNode
    )

    fun resolve(predictions: List<ModelPredictionInput>): TaxonomicResolutionResult {
        val datasetSpec = index.datasetSpec(SOURCE_ID)
            ?: throw ClassificationIndexException("Dataset descriptor '$SOURCE_ID' not found in ClassificationIndex.")
        val resolutionThreshold = max(
            datasetSpec.resolutionConfig.minConfidenceThreshold,
            OfflineConfidencePolicy.ACCEPTED_MIN_SCORE.toFloat()
        )

        val sorted = predictions
            .filter { it.score.isFinite() && it.score >= 0f }
            .sortedByDescending { it.score }

        val traces = mutableListOf<PredictionTrace>()
        val activeTaxa = mutableListOf<ResolvedLabelCandidate>()
        val matchedAttributes = mutableListOf<NonTaxonomicAttribute>()
        var excludedCount = 0
        var stringFallbackUsed = false

        for (pred in sorted) {
            val lookup = index.resolveSourcePrediction(SOURCE_ID, pred)
            if (lookup.method == MappingResolutionMethod.STRING_FALLBACK) {
                stringFallbackUsed = true
            }
            val record = lookup.record
            if (record == null) {
                traces += PredictionTrace(
                    rawIndex = pred.index,
                    rawLabel = pred.rawLabel,
                    score = pred.score,
                    mappingId = null,
                    method = lookup.method,
                    targetKind = MappingTargetKind.UNMAPPED,
                    resolvedTargetIds = emptyList()
                )
                continue
            }
            if (record.isExcluded) {
                excludedCount++
                traces += PredictionTrace(
                    rawIndex = pred.index,
                    rawLabel = pred.rawLabel,
                    score = pred.score,
                    mappingId = record.mappingId,
                    method = lookup.method,
                    targetKind = MappingTargetKind.EXCLUDED,
                    resolvedTargetIds = emptyList(),
                    exclusionCategory = record.exclusionCategory,
                    exclusionReason = record.exclusionReason
                )
                continue
            }
            when (record.targetType) {
                MappingTargetType.ATTRIBUTE -> {
                    val attr = record.canonicalTargetId?.let { index.attributesById[it] }
                    if (attr != null && matchedAttributes.none { it.id == attr.id }) {
                        matchedAttributes += attr
                    }
                    traces += PredictionTrace(
                        rawIndex = pred.index,
                        rawLabel = pred.rawLabel,
                        score = pred.score,
                        mappingId = record.mappingId,
                        method = lookup.method,
                        targetKind = MappingTargetKind.ATTRIBUTE,
                        resolvedTargetIds = listOfNotNull(record.canonicalTargetId)
                    )
                }
                MappingTargetType.CLASSIFICATION_NODE -> {
                    val node = record.canonicalTargetId
                        ?.let { index.nearestResolvableAncestor(it, allowBroadClassFallback = true) }
                    traces += PredictionTrace(
                        rawIndex = pred.index,
                        rawLabel = pred.rawLabel,
                        score = pred.score,
                        mappingId = record.mappingId,
                        method = lookup.method,
                        targetKind = MappingTargetKind.TAXON,
                        resolvedTargetIds = listOfNotNull(node?.id)
                    )
                    if (node != null && pred.score >= OBSERVER_INFERENCE_FLOOR) {
                        activeTaxa += ResolvedLabelCandidate(
                            input = pred,
                            record = record,
                            node = node
                        )
                    }
                }
                null -> Unit
            }
        }

        val strongTaxa = activeTaxa.filter { it.input.score >= resolutionThreshold }
        val supportingTaxa = activeTaxa.filter { it.input.score < resolutionThreshold }
        val clues = buildClues(activeTaxa)

        if (strongTaxa.isEmpty()) {
            val bestLow = supportingTaxa.firstOrNull()
            return TaxonomicResolutionResult.LowConfidence(
                bestCandidate = bestLow?.node,
                bestScore = bestLow?.input?.score,
                reason = bestLow?.let {
                    "Best Observer candidate '${it.node.canonicalName}' scored ${(it.input.score * 100).toInt()}% (< 50%)"
                } ?: "No wildlife match reached Observer confidence threshold",
                supportingClues = clues,
                attributes = matchedAttributes,
                diagnostics = buildDiagnostics(
                    strategy = "below_resolution_threshold",
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = matchedAttributes,
                    traces = traces
                )
            )
        }

        val strongEligible = strongTaxa.filter {
            it.node.resolutionEligibility == ResolutionEligibility.ELIGIBLE
        }
        val strongBroad = strongTaxa.filter {
            it.node.resolutionEligibility == ResolutionEligibility.BROAD_CLASS_FALLBACK
        }

        if (strongEligible.isEmpty()) {
            val broadWinner = strongBroad.first()
            return TaxonomicResolutionResult.Accepted(
                node = broadWinner.node,
                confidence = broadWinner.input.score,
                reason = "ObserverBroad(${broadWinner.node.canonicalName}:${(broadWinner.input.score * 100).toInt()}%)",
                supportingClues = clues,
                attributes = matchedAttributes,
                diagnostics = buildDiagnostics(
                    strategy = "strong_broad_class_fallback",
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = matchedAttributes,
                    traces = traces
                )
            )
        }

        // Identify conflicting siblings near the top vs hierarchical specialization within strongEligible (>= 50%).
        val dominant = strongEligible.first()
        val competingSibling = strongEligible.drop(1).firstOrNull { other ->
            val neitherAncestor = !index.isPrimaryAncestor(dominant.node.id, other.node.id) &&
                !index.isPrimaryAncestor(other.node.id, dominant.node.id)
            neitherAncestor && (dominant.input.score - other.input.score) <= SIBLING_TIE_MARGIN
        }
        if (competingSibling != null) {
            val lca = index.lowestCommonAncestor(listOf(dominant.node.id, competingSibling.node.id))
                ?.let { index.nearestResolvableAncestor(it.id, allowBroadClassFallback = false) }
            if (lca != null && lca.depth >= MIN_ELIGIBLE_LCA_DEPTH) {
                val explicitAncestor = strongTaxa.firstOrNull { it.node.id == lca.id }
                val lcaScore = explicitAncestor?.input?.score
                    ?: min(dominant.input.score, competingSibling.input.score)
                return TaxonomicResolutionResult.Accepted(
                    node = lca,
                    confidence = lcaScore,
                    reason = "Observer(${lca.canonicalName}:${(lcaScore * 100).toInt()}% semantic LCA)",
                    supportingClues = clues,
                    attributes = matchedAttributes,
                    diagnostics = buildDiagnostics(
                        strategy = "multilabel_sibling_conflict_lca",
                        lcaRolledUpFrom = listOf(dominant.input.rawLabel, competingSibling.input.rawLabel),
                        excludedCount = excludedCount,
                        stringFallbackUsed = stringFallbackUsed,
                        attributes = matchedAttributes,
                        traces = traces
                    )
                )
            }
        }

        // Among strong (>= 50%) labels compatible with the strongest branch, prefer the deepest
        // (most specific) eligible node — never letting < 50% supporting labels override.
        val mostSpecificInDominantBranch = strongEligible
            .filter { cand ->
                cand.node.id == dominant.node.id ||
                    index.isPrimaryAncestor(dominant.node.id, cand.node.id) ||
                    index.isPrimaryAncestor(cand.node.id, dominant.node.id)
            }
            .maxWithOrNull(
                compareBy<ResolvedLabelCandidate> { it.node.depth }
                    .thenBy { it.input.score }
            ) ?: dominant

        return TaxonomicResolutionResult.Accepted(
            node = mostSpecificInDominantBranch.node,
            confidence = mostSpecificInDominantBranch.input.score,
            reason = "Observer(${mostSpecificInDominantBranch.node.canonicalName}:${(mostSpecificInDominantBranch.input.score * 100).toInt()}%)",
            supportingClues = clues,
            attributes = matchedAttributes,
            diagnostics = buildDiagnostics(
                strategy = if (mostSpecificInDominantBranch.node.id != dominant.node.id) {
                    "multilabel_specific_descendant_selected"
                } else {
                    "multilabel_strong_eligible"
                },
                excludedCount = excludedCount,
                stringFallbackUsed = stringFallbackUsed,
                attributes = matchedAttributes,
                traces = traces
            )
        )
    }

    private fun buildClues(activeTaxa: List<ResolvedLabelCandidate>): List<String> =
        activeTaxa
            .take(3)
            .map { "${it.node.canonicalName} (${(it.input.score * 100).toInt()}%)" }
            .distinct()

    private fun buildDiagnostics(
        strategy: String,
        lcaRolledUpFrom: List<String> = emptyList(),
        excludedCount: Int,
        stringFallbackUsed: Boolean,
        attributes: List<NonTaxonomicAttribute>,
        traces: List<PredictionTrace>
    ): ResolutionDiagnostics = ResolutionDiagnostics(
        datasetVersion = index.versionInfo.releaseVersion,
        specVersion = index.versionInfo.specVersion,
        datasetSha256 = index.versionInfo.sha256,
        sourceId = SOURCE_ID,
        policyName = "MultiLabelSemanticResolver",
        strategy = strategy,
        lcaRolledUpFrom = lcaRolledUpFrom,
        excludedPredictionCount = excludedCount,
        stringFallbackUsed = stringFallbackUsed,
        matchedAttributes = attributes.map { it.id },
        traces = traces
    )

    companion object {
        const val SOURCE_ID = "mlkit-image-labeling"
        const val OBSERVER_INFERENCE_FLOOR = 0.20f
        private const val SIBLING_TIE_MARGIN = 0.10f
        private const val MIN_ELIGIBLE_LCA_DEPTH = 5
    }
}
