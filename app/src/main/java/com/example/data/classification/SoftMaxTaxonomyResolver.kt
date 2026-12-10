package com.example.data.classification

import com.example.data.models.OfflineConfidencePolicy
import kotlin.math.max

/**
 * Confidence-aware semantic taxonomy resolver for ImageNet-1K softmax classifiers
 * (Scout Lite0 and Ranger Lite2).
 *
 * Heuristics:
 * - Top-1 > 0.75: prefer Top-1 when valid and sufficiently specific (handling composite splits via Top-5 or LCA).
 * - Top-1 in 0.50..0.75: evaluate Top-5 semantic agreement and tightly bounded LCA roll-up when closely contested.
 * - Top-1 < 0.50: treat Top-1 as uncertain; use Top-5 only to identify an eligible broader clade when evidence agrees.
 * - Predictions below `minConfidenceThreshold` (down to `ROLLUP_MEMBER_MIN_SCORE` / `> 0`) are preserved for
 *   low-confidence clade consensus, composite-split disambiguation, and fallback `bestCandidate` reporting.
 */
class SoftMaxTaxonomyResolver(
    private val index: ClassificationIndex
) {
    private data class ActiveTaxonCandidate(
        val input: ModelPredictionInput,
        val record: SourceMappingRecord,
        val resolvedNodes: List<ClassificationNode>,
        val isCompositeSplit: Boolean
    )

    fun resolve(predictions: List<ModelPredictionInput>): TaxonomicResolutionResult {
        val datasetSpec = index.datasetSpec(SOURCE_ID)
            ?: throw ClassificationIndexException("Dataset descriptor '$SOURCE_ID' not found in ClassificationIndex.")
        val minSignalThreshold = datasetSpec.resolutionConfig.minConfidenceThreshold
        val outlierDropRatio = datasetSpec.resolutionConfig.outlierDropRatio

        val sorted = predictions
            .filter { it.score.isFinite() && it.score >= 0f }
            .sortedByDescending { it.score }

        val traces = mutableListOf<PredictionTrace>()
        val allMappedTaxa = mutableListOf<ActiveTaxonCandidate>()
        val activeTaxa = mutableListOf<ActiveTaxonCandidate>()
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
                    val targets = if (record.mappingRelation == MappingRelation.COMPOSITE_SPLIT) {
                        record.candidateTargetIds.mapNotNull { id ->
                            index.nearestResolvableAncestor(id, allowBroadClassFallback = true)
                        }.distinctBy { it.id }
                    } else {
                        val node = record.canonicalTargetId
                            ?.let { index.nearestResolvableAncestor(it, allowBroadClassFallback = true) }
                        listOfNotNull(node)
                    }
                    val kind = if (record.mappingRelation == MappingRelation.COMPOSITE_SPLIT) {
                        MappingTargetKind.COMPOSITE_SPLIT
                    } else {
                        MappingTargetKind.TAXON
                    }
                    traces += PredictionTrace(
                        rawIndex = pred.index,
                        rawLabel = pred.rawLabel,
                        score = pred.score,
                        mappingId = record.mappingId,
                        method = lookup.method,
                        targetKind = kind,
                        resolvedTargetIds = targets.map { it.id }
                    )
                    if (targets.isNotEmpty() && pred.score > 0f) {
                        val candidate = ActiveTaxonCandidate(
                            input = pred,
                            record = record,
                            resolvedNodes = targets,
                            isCompositeSplit = record.mappingRelation == MappingRelation.COMPOSITE_SPLIT
                        )
                        allMappedTaxa += candidate
                        if (pred.score >= minSignalThreshold) {
                            activeTaxa += candidate
                        }
                    }
                }
                null -> Unit
            }
        }

        val clueCandidates = if (activeTaxa.isNotEmpty()) activeTaxa else allMappedTaxa
        val clues = buildSupportingClues(clueCandidates)
        val rollupWindow = allMappedTaxa
            .filter { it.input.score >= ROLLUP_MEMBER_MIN_SCORE }
            .take(5)
        val top1 = activeTaxa.firstOrNull()

        if (top1 != null) {
            val top5Window = activeTaxa.take(5)
            val compositePeers = rollupWindow.drop(1)
            val top1Score = top1.input.score
            val outlierFloor = max(minSignalThreshold, top1Score * outlierDropRatio)
            val nonOutliers = top5Window.filter { it.input.score >= outlierFloor }

            // Band 1: Top-1 > 75%
            if (top1Score > OfflineConfidencePolicy.HIGH_MIN_SCORE.toFloat()) {
                return resolveCompositeOrDirect(
                    primary = top1,
                    peers = compositePeers,
                    bandLabel = "top1_high_confidence",
                    clues = clues,
                    attributes = matchedAttributes,
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    traces = traces
                )
            }

            // Band 2: Top-1 in [50%, 75%]
            if (OfflineConfidencePolicy.isAccepted(top1Score)) {
                if (top1.isCompositeSplit) {
                    return resolveCompositeOrDirect(
                        primary = top1,
                        peers = compositePeers,
                        bandLabel = "top1_accepted_composite_split",
                        clues = clues,
                        attributes = matchedAttributes,
                        excludedCount = excludedCount,
                        stringFallbackUsed = stringFallbackUsed,
                        traces = traces
                    )
                }

                val top1Node = top1.resolvedNodes.first()
                val singleCompetitor = nonOutliers.drop(1).firstOrNull { !it.isCompositeSplit }
                if (singleCompetitor != null) {
                    val runnerUpNode = singleCompetitor.resolvedNodes.first()
                    val margin = top1Score - singleCompetitor.input.score
                    val neitherIsAncestor = !index.isPrimaryAncestor(top1Node.id, runnerUpNode.id) &&
                        !index.isPrimaryAncestor(runnerUpNode.id, top1Node.id)
                    if (neitherIsAncestor &&
                        singleCompetitor.input.score >= COMPETITOR_ROLLUP_MIN_SCORE &&
                        margin <= TIGHT_CONTEST_MARGIN
                    ) {
                        val lca = index.lowestCommonAncestor(listOf(top1Node.id, runnerUpNode.id))
                            ?.let { index.nearestResolvableAncestor(it.id, allowBroadClassFallback = false) }
                        if (lca != null && lca.depth >= MIN_NARROW_ROLLUP_DEPTH) {
                            val cladeSupporters = top5Window.filter { cand ->
                                cand.resolvedNodes.all { index.isPrimaryAncestor(lca.id, it.id) }
                            }
                            val rolledUpScore = cladeSupporters
                                .sumOf { it.input.score.toDouble() }
                                .toFloat()
                                .coerceIn(top1Score, 1.0f)
                            return TaxonomicResolutionResult.Accepted(
                                node = lca,
                                confidence = rolledUpScore,
                                reason = "SoftMax(${lca.canonicalName}:${(rolledUpScore * 100).toInt()}% via Top-5 LCA)",
                                supportingClues = clues,
                                attributes = matchedAttributes,
                                diagnostics = buildDiagnostics(
                                    strategy = "top5_tight_contest_lca_rollup",
                                    lcaRolledUpFrom = cladeSupporters.map { it.input.rawLabel },
                                    excludedCount = excludedCount,
                                    stringFallbackUsed = stringFallbackUsed,
                                    attributes = matchedAttributes,
                                    traces = traces
                                )
                            )
                        }
                    }
                }

                return TaxonomicResolutionResult.Accepted(
                    node = top1Node,
                    confidence = top1Score,
                    reason = "SoftMax(${top1Node.canonicalName}:${(top1Score * 100).toInt()}%)",
                    supportingClues = clues,
                    attributes = matchedAttributes,
                    diagnostics = buildDiagnostics(
                        strategy = "top1_accepted_preference",
                        excludedCount = excludedCount,
                        stringFallbackUsed = stringFallbackUsed,
                        attributes = matchedAttributes,
                        traces = traces
                    )
                )
            }
        }

        // Band 3: Top-1 < 50% (or no single taxon >= minSignalThreshold) ->
        // Roll up ONLY when multiple Top-5 candidates (>= ROLLUP_MEMBER_MIN_SCORE) strongly agree on an eligible clade
        val lowBandRollup = findCoherentLowConfidenceRollup(rollupWindow)
        if (lowBandRollup != null) {
            return TaxonomicResolutionResult.Accepted(
                node = lowBandRollup.ancestor,
                confidence = lowBandRollup.combinedScore,
                reason = "SoftMax(${lowBandRollup.ancestor.canonicalName}:${(lowBandRollup.combinedScore * 100).toInt()}% clade consensus)",
                supportingClues = clues,
                attributes = matchedAttributes,
                diagnostics = buildDiagnostics(
                    strategy = "low_confidence_top5_clade_rollup",
                    lcaRolledUpFrom = lowBandRollup.members.map { it.input.rawLabel },
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = matchedAttributes,
                    traces = traces
                )
            )
        }

        val bestTaxon = top1 ?: allMappedTaxa.firstOrNull()
        if (bestTaxon == null) {
            return TaxonomicResolutionResult.LowConfidence(
                bestCandidate = null,
                bestScore = null,
                reason = if (excludedCount > 0) {
                    "No active wildlife classification met minimum softmax evidence threshold ($excludedCount non-animal/excluded)."
                } else {
                    "No wildlife match reached classifier threshold."
                },
                supportingClues = clues,
                attributes = matchedAttributes,
                diagnostics = buildDiagnostics(
                    strategy = "no_active_animal_candidates",
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = matchedAttributes,
                    traces = traces
                )
            )
        }

        val bestCandidate = resolveBestCandidateNode(bestTaxon)
        val bestScore = bestTaxon.input.score
        return TaxonomicResolutionResult.LowConfidence(
            bestCandidate = bestCandidate,
            bestScore = bestScore,
            reason = bestCandidate?.let {
                "Best candidate '${it.canonicalName}' scored ${(bestScore * 100).toInt()}% (< 50%)"
            } ?: "No wildlife match reached confidence threshold",
            supportingClues = clues,
            attributes = matchedAttributes,
            diagnostics = buildDiagnostics(
                strategy = "uncertain_below_50",
                excludedCount = excludedCount,
                stringFallbackUsed = stringFallbackUsed,
                attributes = matchedAttributes,
                traces = traces
            )
        )
    }

    private fun resolveBestCandidateNode(candidate: ActiveTaxonCandidate): ClassificationNode? =
        if (candidate.isCompositeSplit) {
            index.lowestCommonAncestor(candidate.resolvedNodes.map { it.id })
                ?.let { index.nearestResolvableAncestor(it.id, allowBroadClassFallback = true) }
        } else {
            candidate.resolvedNodes.firstOrNull()
        }

    private fun resolveCompositeOrDirect(
        primary: ActiveTaxonCandidate,
        peers: List<ActiveTaxonCandidate>,
        bandLabel: String,
        clues: List<String>,
        attributes: List<NonTaxonomicAttribute>,
        excludedCount: Int,
        stringFallbackUsed: Boolean,
        traces: List<PredictionTrace>
    ): TaxonomicResolutionResult {
        if (!primary.isCompositeSplit) {
            val node = primary.resolvedNodes.first()
            return TaxonomicResolutionResult.Accepted(
                node = node,
                confidence = primary.input.score,
                reason = "SoftMax(${node.canonicalName}:${(primary.input.score * 100).toInt()}%)",
                supportingClues = clues,
                attributes = attributes,
                diagnostics = buildDiagnostics(
                    strategy = bandLabel,
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = attributes,
                    traces = traces
                )
            )
        }

        // Composite split (e.g., red wolf / maned wolf OR porcupine / hedgehog):
        // Check if remaining active predictions uniquely support one candidate branch.
        val supportedCandidates = primary.resolvedNodes.filter { candidate ->
            peers.any { peer ->
                peer.resolvedNodes.any { peerNode ->
                    peerNode.id == candidate.id ||
                        index.isPrimaryAncestor(candidate.id, peerNode.id) ||
                        (candidate.primaryParentId != null && candidate.primaryParentId == peerNode.primaryParentId)
                }
            }
        }
        if (supportedCandidates.size == 1) {
            val disambiguated = supportedCandidates.first()
            return TaxonomicResolutionResult.Accepted(
                node = disambiguated,
                confidence = primary.input.score,
                reason = "SoftMax(${disambiguated.canonicalName}:${(primary.input.score * 100).toInt()}% disambiguated)",
                supportingClues = clues,
                attributes = attributes,
                diagnostics = buildDiagnostics(
                    strategy = "${bandLabel}_composite_disambiguated",
                    compositeSplitResolvedFrom = primary.record.mappingId,
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = attributes,
                    traces = traces
                )
            )
        }

        val lca = index.lowestCommonAncestor(primary.resolvedNodes.map { it.id })
            ?.let { index.nearestResolvableAncestor(it.id, allowBroadClassFallback = true) }
        if (lca != null) {
            return TaxonomicResolutionResult.Accepted(
                node = lca,
                confidence = primary.input.score,
                reason = "SoftMax(${lca.canonicalName}:${(primary.input.score * 100).toInt()}% composite LCA)",
                supportingClues = clues,
                attributes = attributes,
                diagnostics = buildDiagnostics(
                    strategy = "${bandLabel}_composite_lca",
                    lcaRolledUpFrom = primary.resolvedNodes.map { it.canonicalName },
                    compositeSplitResolvedFrom = primary.record.mappingId,
                    excludedCount = excludedCount,
                    stringFallbackUsed = stringFallbackUsed,
                    attributes = attributes,
                    traces = traces
                )
            )
        }

        return TaxonomicResolutionResult.LowConfidence(
            bestCandidate = null,
            bestScore = primary.input.score,
            reason = "Composite mapping '${primary.input.rawLabel}' has no resolvable eligible ancestor.",
            supportingClues = clues,
            attributes = attributes,
            diagnostics = buildDiagnostics(
                strategy = "${bandLabel}_composite_unresolved",
                compositeSplitResolvedFrom = primary.record.mappingId,
                excludedCount = excludedCount,
                stringFallbackUsed = stringFallbackUsed,
                attributes = attributes,
                traces = traces
            )
        )
    }

    private data class CladeRollup(
        val ancestor: ClassificationNode,
        val members: List<ActiveTaxonCandidate>,
        val combinedScore: Float
    )

    private fun findCoherentLowConfidenceRollup(top5: List<ActiveTaxonCandidate>): CladeRollup? {
        val singles = top5.filter { !it.isCompositeSplit && it.resolvedNodes.size == 1 }
        if (singles.size < 2) return null

        val candidateAncestors = singles
            .flatMap { it.resolvedNodes.first().ancestorPath }
            .distinct()
            .mapNotNull { index.nodeById(it) }
            .filter {
                it.resolutionEligibility == ResolutionEligibility.ELIGIBLE &&
                    it.depth >= MIN_NARROW_ROLLUP_DEPTH
            }
            .sortedByDescending { it.depth }

        for (anc in candidateAncestors) {
            val members = singles.filter { index.isPrimaryAncestor(anc.id, it.resolvedNodes.first().id) }
            if (members.size < 2) continue
            val combined = members.sumOf { it.input.score.toDouble() }.toFloat().coerceAtMost(1.0f)
            if (!OfflineConfidencePolicy.isAccepted(combined)) continue
            val outsideMax = singles
                .filterNot { it in members }
                .maxOfOrNull { it.input.score } ?: 0f
            if (outsideMax > combined * 0.5f) continue
            return CladeRollup(ancestor = anc, members = members, combinedScore = combined)
        }
        return null
    }

    private fun buildSupportingClues(activeTaxa: List<ActiveTaxonCandidate>): List<String> =
        activeTaxa
            .take(3)
            .mapNotNull { cand ->
                val label = if (cand.isCompositeSplit) {
                    index.lowestCommonAncestor(cand.resolvedNodes.map { it.id })
                        ?.let { index.nearestResolvableAncestor(it.id, allowBroadClassFallback = true) }
                        ?.canonicalName
                        ?: cand.resolvedNodes.firstOrNull()?.canonicalName
                } else {
                    cand.resolvedNodes.firstOrNull()?.canonicalName
                } ?: return@mapNotNull null
                "$label (${(cand.input.score * 100).toInt()}%)"
            }
            .distinct()

    private fun buildDiagnostics(
        strategy: String,
        lcaRolledUpFrom: List<String> = emptyList(),
        compositeSplitResolvedFrom: String? = null,
        excludedCount: Int,
        stringFallbackUsed: Boolean,
        attributes: List<NonTaxonomicAttribute>,
        traces: List<PredictionTrace>
    ): ResolutionDiagnostics = ResolutionDiagnostics(
        datasetVersion = index.versionInfo.releaseVersion,
        specVersion = index.versionInfo.specVersion,
        datasetSha256 = index.versionInfo.sha256,
        sourceId = SOURCE_ID,
        policyName = "SoftMaxTaxonomyResolver",
        strategy = strategy,
        lcaRolledUpFrom = lcaRolledUpFrom,
        compositeSplitResolvedFrom = compositeSplitResolvedFrom,
        excludedPredictionCount = excludedCount,
        stringFallbackUsed = stringFallbackUsed,
        matchedAttributes = attributes.map { it.id },
        traces = traces
    )

    companion object {
        const val SOURCE_ID = "imagenet-1k"
        private const val ROLLUP_MEMBER_MIN_SCORE = 0.05f
        private const val COMPETITOR_ROLLUP_MIN_SCORE = 0.25f
        private const val TIGHT_CONTEST_MARGIN = 0.15f
        private const val MIN_NARROW_ROLLUP_DEPTH = 5
    }
}
