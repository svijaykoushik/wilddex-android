package com.example.data.ai

import com.example.data.classification.ClassificationIndex
import com.example.data.classification.GranularityLevel
import com.example.data.classification.MappingResolutionMethod
import com.example.data.classification.MappingTargetKind
import com.example.data.classification.PredictionTrace
import com.example.data.classification.ResolutionEligibility
import com.example.data.classification.SourceMappingRecord
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.models.AiEngineSource
import com.example.data.models.IdentificationCandidate
import com.example.data.models.IdentificationDetails
import com.example.data.models.IdentificationMappingDetails
import java.util.Locale

internal object IdentificationProvenanceBuilder {

    fun buildForOfflineResolution(
        resolution: TaxonomicResolutionResult.Accepted,
        index: ClassificationIndex,
        aiSource: AiEngineSource,
        resolvedCommonName: String,
        resolvedScientificName: String
    ): IdentificationDetails {
        val diag = resolution.diagnostics
        val sortedTraces = diag.traces
            .filter { it.score.isFinite() && it.score >= 0f }
            .sortedByDescending { it.score }

        val topTrace = sortedTraces.firstOrNull()
        val sourceSpec = index.datasetSpec(diag.sourceId)
        val sourceDisplayName = sourceSpec?.displayName

        val strategy = diag.strategy
        val isLcaRollup = strategy == "top5_tight_contest_lca_rollup" ||
            strategy == "low_confidence_top5_clade_rollup" ||
            strategy == "multilabel_sibling_conflict_lca"
        val isCompositeLca = strategy.endsWith("_composite_lca")
        val isCompositeDisambiguated = strategy.endsWith("_composite_disambiguated")

        val rolledUpLabelSet = if (isLcaRollup) {
            diag.lcaRolledUpFrom.toSet()
        } else {
            emptySet()
        }

        val selectedTrace = when {
            isCompositeDisambiguated || isCompositeLca -> {
                sortedTraces.firstOrNull { it.mappingId == diag.compositeSplitResolvedFrom }
                    ?: sortedTraces.firstOrNull { it.targetKind == MappingTargetKind.COMPOSITE_SPLIT }
            }
            isLcaRollup -> null
            else -> sortedTraces.firstOrNull { trace ->
                (trace.targetKind == MappingTargetKind.TAXON || trace.targetKind == MappingTargetKind.COMPOSITE_SPLIT) &&
                    resolution.node.id in trace.resolvedTargetIds
            }
        }

        val candidates = sortedTraces
            .take(IdentificationDetails.MAX_CANDIDATES)
            .map { trace ->
                val role = when {
                    trace.targetKind == MappingTargetKind.EXCLUDED -> IdentificationCandidate.ROLE_EXCLUDED
                    trace.targetKind == MappingTargetKind.ATTRIBUTE -> IdentificationCandidate.ROLE_ATTRIBUTE
                    trace.targetKind == MappingTargetKind.UNMAPPED -> IdentificationCandidate.ROLE_UNMAPPED
                    trace == selectedTrace -> IdentificationCandidate.ROLE_SELECTED
                    isLcaRollup && trace.rawLabel in rolledUpLabelSet -> IdentificationCandidate.ROLE_ROLLED_UP
                    else -> IdentificationCandidate.ROLE_SUPPORTING
                }
                IdentificationCandidate(
                    rawLabel = trace.rawLabel.take(160),
                    score = trace.score.toDouble().coerceIn(0.0, 1.0),
                    role = role
                )
            }

        val mapping = buildMappingDetails(
            resolution = resolution,
            index = index,
            sortedTraces = sortedTraces,
            selectedTrace = selectedTrace,
            topTrace = topTrace,
            sourceDisplayName = sourceDisplayName,
            resolvedCommonName = resolvedCommonName,
            resolvedScientificName = resolvedScientificName
        )

        return IdentificationDetails(
            schemaVersion = IdentificationDetails.CURRENT_SCHEMA_VERSION,
            modelName = displayModelName(aiSource),
            modelKey = aiSource.storageKey,
            topLabel = topTrace?.rawLabel?.take(160),
            topScore = topTrace?.score?.toDouble()?.coerceIn(0.0, 1.0),
            candidates = candidates,
            mapping = mapping,
            executionNote = null
        )
    }

    fun buildForGemini(
        aiSource: AiEngineSource,
        resolvedCommonName: String,
        resolvedScientificName: String
    ): IdentificationDetails {
        val modeNote = when (aiSource) {
            AiEngineSource.GEMINI_NANO ->
                "Identified directly via on-device multimodal vision ($resolvedCommonName, $resolvedScientificName) rather than a fixed label index."
            else ->
                "Identified directly via cloud multimodal vision ($resolvedCommonName, $resolvedScientificName) rather than a fixed label index."
        }
        return IdentificationDetails(
            schemaVersion = IdentificationDetails.CURRENT_SCHEMA_VERSION,
            modelName = aiSource.badgeLabel,
            modelKey = aiSource.storageKey,
            topLabel = null,
            topScore = null,
            candidates = emptyList(),
            mapping = null,
            executionNote = modeNote.take(300)
        )
    }

    private fun buildMappingDetails(
        resolution: TaxonomicResolutionResult.Accepted,
        index: ClassificationIndex,
        sortedTraces: List<PredictionTrace>,
        selectedTrace: PredictionTrace?,
        topTrace: PredictionTrace?,
        sourceDisplayName: String?,
        resolvedCommonName: String,
        resolvedScientificName: String
    ): IdentificationMappingDetails {
        val diag = resolution.diagnostics
        val node = resolution.node
        val strategy = diag.strategy

        val originalClassification: String
        val mappingRelation: String
        val resolutionSummary: String
        var rolledUpCandidates: List<String> = emptyList()
        var ancestorRolledUpConfidence: Double? = null

        when {
            strategy.endsWith("_composite_disambiguated") -> {
                val compositeRecord = findMappingById(index, diag.sourceId, diag.compositeSplitResolvedFrom)
                val candidateNames = compositeRecord?.candidateTargetIds
                    ?.mapNotNull { index.nodeById(it)?.canonicalName?.let(::formatIndexNodeName) }
                    .orEmpty()
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = selectedTrace?.rawLabel
                    ?: compositeRecord?.sourceLabel
                    ?: node.canonicalName
                mappingRelation = "Composite label disambiguated"
                resolutionSummary = if (candidateNames.size > 1) {
                    "Model label covers multiple species (${candidateNames.joinToString(", ")}); supporting predictions narrowed it to $nodeDisplay."
                } else {
                    "Supporting model predictions disambiguated the composite label to $nodeDisplay."
                }
                rolledUpCandidates = candidateNames.take(8)
            }

            strategy.endsWith("_composite_lca") -> {
                val compositeRecord = findMappingById(index, diag.sourceId, diag.compositeSplitResolvedFrom)
                val candidateNames = diag.lcaRolledUpFrom.map(::formatIndexNodeName).ifEmpty {
                    compositeRecord?.candidateTargetIds
                        ?.mapNotNull { index.nodeById(it)?.canonicalName?.let(::formatIndexNodeName) }
                        .orEmpty()
                }
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = selectedTrace?.rawLabel
                    ?: compositeRecord?.sourceLabel
                    ?: candidateNames.joinToString(" / ")
                mappingRelation = "Common ancestor of composite label"
                resolutionSummary = if (candidateNames.isNotEmpty()) {
                    "Model label spans multiple species (${candidateNames.joinToString(", ")}); WildDex grouped them under $nodeDisplay."
                } else {
                    "Composite model label resolved to shared ancestor $nodeDisplay."
                }
                rolledUpCandidates = candidateNames.take(8)
            }

            strategy == "top5_tight_contest_lca_rollup" -> {
                val rolledLabels = diag.lcaRolledUpFrom
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = rolledLabels.joinToString(" + ")
                    .ifBlank { topTrace?.rawLabel ?: node.canonicalName }
                mappingRelation = "Shared ancestor consensus"
                resolutionSummary = if (rolledLabels.isNotEmpty()) {
                    "Close top candidates (${rolledLabels.joinToString(", ")}) shared a common branch, so WildDex resolved to $nodeDisplay."
                } else {
                    "Close top candidates resolved to their common ancestor $nodeDisplay."
                }
                rolledUpCandidates = rolledLabels.take(8)
                ancestorRolledUpConfidence = resolution.confidence.toDouble().coerceIn(0.0, 1.0)
            }

            strategy == "low_confidence_top5_clade_rollup" -> {
                val rolledLabels = diag.lcaRolledUpFrom
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = rolledLabels.joinToString(" + ")
                    .ifBlank { topTrace?.rawLabel ?: node.canonicalName }
                mappingRelation = "Clade consensus roll-up"
                resolutionSummary = if (rolledLabels.isNotEmpty()) {
                    "Multiple candidates (${rolledLabels.joinToString(", ")}) agreed on the same wildlife group, resolving to $nodeDisplay."
                } else {
                    "Multiple top candidates agreed on the $nodeDisplay wildlife group."
                }
                rolledUpCandidates = rolledLabels.take(8)
                ancestorRolledUpConfidence = resolution.confidence.toDouble().coerceIn(0.0, 1.0)
            }

            strategy == "multilabel_sibling_conflict_lca" -> {
                val rolledLabels = diag.lcaRolledUpFrom
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = rolledLabels.joinToString(" + ")
                    .ifBlank { topTrace?.rawLabel ?: node.canonicalName }
                mappingRelation = "Common ancestor of competing labels"
                resolutionSummary = if (rolledLabels.isNotEmpty()) {
                    "Competing labels (${rolledLabels.joinToString(", ")}) scored closely, resolving to shared group $nodeDisplay."
                } else {
                    "Competing labels resolved to shared wildlife group $nodeDisplay."
                }
                rolledUpCandidates = rolledLabels.take(8)
                val hasExplicitNodePrediction = sortedTraces.any { trace ->
                    node.id in trace.resolvedTargetIds && trace.score >= 0.50f
                }
                if (!hasExplicitNodePrediction) {
                    ancestorRolledUpConfidence = resolution.confidence.toDouble().coerceIn(0.0, 1.0)
                }
            }

            strategy == "multilabel_specific_descendant_selected" -> {
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = selectedTrace?.rawLabel ?: topTrace?.rawLabel ?: node.canonicalName
                val dominantEligible = sortedTraces.firstOrNull { trace ->
                    trace.targetKind == MappingTargetKind.TAXON &&
                        trace.resolvedTargetIds.firstOrNull()?.let { id ->
                            index.nodeById(id)?.resolutionEligibility == ResolutionEligibility.ELIGIBLE
                        } == true
                }
                mappingRelation = "Specific match selected"
                resolutionSummary = if (dominantEligible != null && !dominantEligible.rawLabel.equals(originalClassification, ignoreCase = true)) {
                    "Selected $nodeDisplay as a more specific match beneath broader label \"${dominantEligible.rawLabel}\"."
                } else {
                    "Selected the most specific wildlife entry along the strongest detected branch."
                }
            }

            strategy == "strong_broad_class_fallback" -> {
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = selectedTrace?.rawLabel ?: topTrace?.rawLabel ?: node.canonicalName
                mappingRelation = "Broad wildlife group match"
                resolutionSummary = "Only a broad wildlife class reached confirmation confidence, matching $nodeDisplay."
            }

            else -> {
                val matchedRecord = findMappingById(index, diag.sourceId, selectedTrace?.mappingId)
                val directNode = matchedRecord?.canonicalTargetId?.let { index.nodeById(it) }
                val nodeDisplay = formatIndexNodeName(node.canonicalName)
                originalClassification = selectedTrace?.rawLabel ?: topTrace?.rawLabel ?: node.canonicalName
                if (directNode != null && directNode.id != node.id) {
                    mappingRelation = "Broader index ancestor match"
                    resolutionSummary = "Mapped \"${originalClassification}\" (${formatIndexNodeName(directNode.canonicalName)}) to WildDex entry $nodeDisplay."
                } else if (selectedTrace?.method == MappingResolutionMethod.STRING_FALLBACK) {
                    mappingRelation = "Label text index match"
                    resolutionSummary = "Matched model label text directly to WildDex index entry $nodeDisplay."
                } else {
                    mappingRelation = "Direct index match"
                    resolutionSummary = "Matched model classification directly to WildDex index entry $nodeDisplay."
                }
            }
        }

        val taxonomicRank = formatTaxonomicRank(node.linnaeanRank, node.granularityLevel)
        val definition = node.definition.trim().takeIf { it.isNotBlank() }?.take(500)
        val attributeNames = resolution.attributes
            .map { it.canonicalName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(8)

        return IdentificationMappingDetails(
            originalClassification = originalClassification.take(300),
            indexEntryName = formatIndexNodeName(node.canonicalName).take(120),
            resolvedCommonName = resolvedCommonName.take(80),
            resolvedScientificName = resolvedScientificName.take(100),
            mappingRelation = mappingRelation.take(80),
            resolutionSummary = resolutionSummary.take(400),
            taxonomicRank = taxonomicRank?.take(60),
            indexDefinition = definition,
            sourceIndexName = sourceDisplayName?.take(80),
            rolledUpCandidates = rolledUpCandidates,
            supportingAttributes = attributeNames,
            ancestorRolledUpConfidence = ancestorRolledUpConfidence
        )
    }

    private fun findMappingById(
        index: ClassificationIndex,
        sourceId: String,
        mappingId: String?
    ): SourceMappingRecord? {
        if (mappingId.isNullOrBlank()) return null
        return index.mappingsBySourceAndIndex[sourceId]
            ?.values
            ?.firstOrNull { it.mappingId == mappingId }
    }

    private fun displayModelName(aiSource: AiEngineSource): String = when (aiSource) {
        AiEngineSource.OBSERVER -> "Observer"
        AiEngineSource.SCOUT -> "Scout"
        AiEngineSource.RANGER -> "Ranger"
        AiEngineSource.GEMMA_LOCAL -> "Offline Dex"
        AiEngineSource.GEMINI_NANO,
        AiEngineSource.GEMINI_CLOUD -> "Gemini"
        AiEngineSource.SAMPLE -> "Starter Sample"
    }

    private fun formatTaxonomicRank(linnaeanRank: String?, granularityLevel: GranularityLevel): String? {
        val formattedLinnaean = linnaeanRank
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.replace('_', ' ')
            ?.replaceFirstChar { it.titlecase(Locale.US) }
        if (formattedLinnaean != null) return formattedLinnaean

        return when (granularityLevel) {
            GranularityLevel.ROOT -> "Root"
            GranularityLevel.MAJOR_DIVISION -> "Major Division"
            GranularityLevel.MAJOR_CLASS -> "Major Class"
            GranularityLevel.INTERMEDIATE_CLADE -> "Taxonomic Clade"
            GranularityLevel.FAMILY_OR_GROUP -> "Family / Group"
            GranularityLevel.GENUS_OR_SPECIES -> "Genus / Species"
            GranularityLevel.BREED_OR_VARIANT -> "Breed / Variant"
        }
    }

    private fun formatIndexNodeName(rawName: String): String {
        val cleaned = rawName.trim().replace('_', ' ')
        return cleaned.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.any { it.isUpperCase() } && word.any { it.isLowerCase() }) {
                    word
                } else {
                    word.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                }
            }
    }
}
