package com.example.data.classification

import android.content.Context
import com.example.BuildConfig
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Locale

class ClassificationIndex private constructor(
    val versionInfo: ClassificationIndexVersionInfo,
    val metadata: DatasetMetadata,
    val datasetsById: Map<String, DatasetSourceSpec>,
    val nodesById: Map<String, ClassificationNode>,
    val secondaryGroupingsById: Map<String, SecondaryGrouping>,
    val attributesById: Map<String, NonTaxonomicAttribute>,
    val mappingsBySourceAndIndex: Map<String, Map<Int, SourceMappingRecord>>,
    private val mappingsBySourceAndLabel: Map<String, Map<String, List<SourceMappingRecord>>>,
    private val nodesByNormalizedNameOrSynonym: Map<String, List<ClassificationNode>>
) {
    data class SourceLookupResult(
        val record: SourceMappingRecord?,
        val method: MappingResolutionMethod
    )

    fun datasetSpec(sourceId: String): DatasetSourceSpec? = datasetsById[sourceId]

    fun nodeById(nodeId: String): ClassificationNode? = nodesById[nodeId]

    fun resolveSourcePrediction(
        sourceId: String,
        prediction: ModelPredictionInput
    ): SourceLookupResult {
        val rawIndex = prediction.index
        if (rawIndex != null && rawIndex >= 0) {
            val indexed = mappingsBySourceAndIndex[sourceId]?.get(rawIndex)
            return SourceLookupResult(
                record = indexed,
                method = MappingResolutionMethod.INDEX
            )
        }
        val normalizedLabel = normalizeLookupKey(prediction.rawLabel)
        if (normalizedLabel.isBlank()) {
            return SourceLookupResult(record = null, method = MappingResolutionMethod.UNAVAILABLE)
        }
        val bySource = mappingsBySourceAndLabel[sourceId].orEmpty()
        val matched = bySource[normalizedLabel]?.firstOrNull()
            ?: normalizeLookupKey(prediction.rawLabel.substringBefore(","))
                .takeIf { it.isNotBlank() && it != normalizedLabel }
                ?.let { primaryKey -> bySource[primaryKey]?.firstOrNull() }
        return if (matched != null) {
            SourceLookupResult(record = matched, method = MappingResolutionMethod.STRING_FALLBACK)
        } else {
            SourceLookupResult(record = null, method = MappingResolutionMethod.UNAVAILABLE)
        }
    }

    fun isPrimaryAncestor(ancestorId: String, descendantId: String): Boolean {
        val descendant = nodesById[descendantId] ?: return false
        return ancestorId in descendant.ancestorPath
    }

    /**
     * Computes Lowest Common Ancestor strictly along the primary parent hierarchy (`ancestor_path`).
     * Secondary edges and secondary groupings are never treated as taxonomic ancestry.
     */
    fun lowestCommonAncestor(nodeIds: Collection<String>): ClassificationNode? {
        val paths = nodeIds.distinct().mapNotNull { nodesById[it]?.ancestorPath }.filter { it.isNotEmpty() }
        if (paths.isEmpty()) return null
        val minSize = paths.minOf { it.size }
        var lcaId: String? = null
        for (i in 0 until minSize) {
            val candidate = paths[0][i]
            if (paths.all { it[i] == candidate }) {
                lcaId = candidate
            } else {
                break
            }
        }
        return lcaId?.let { nodesById[it] }
    }

    fun nearestResolvableAncestor(
        nodeId: String,
        allowBroadClassFallback: Boolean = true
    ): ClassificationNode? {
        val node = nodesById[nodeId] ?: return null
        for (i in node.ancestorPath.indices.reversed()) {
            val anc = nodesById[node.ancestorPath[i]] ?: continue
            val eligible = when (anc.resolutionEligibility) {
                ResolutionEligibility.ELIGIBLE -> true
                ResolutionEligibility.BROAD_CLASS_FALLBACK -> allowBroadClassFallback
                ResolutionEligibility.STRUCTURAL_ONLY,
                ResolutionEligibility.INELIGIBLE_ROOT -> false
            }
            if (eligible) return anc
        }
        return null
    }

    fun findNodesByNameOrSynonym(rawName: String): List<ClassificationNode> {
        val key = normalizeLookupKey(rawName)
        if (key.isBlank()) return emptyList()
        return nodesByNormalizedNameOrSynonym[key].orEmpty()
    }

    fun secondaryGroupingsForNode(node: ClassificationNode): List<SecondaryGrouping> =
        node.secondaryEdges.mapNotNull { edge -> secondaryGroupingsById[edge.targetId] }.distinctBy { it.id }

    fun scientificLabelForNode(node: ClassificationNode): String {
        val binomial = node.synonyms.firstOrNull { syn ->
            val parts = syn.trim().split(' ')
            parts.size in 2..3 && parts[0].firstOrNull()?.isUpperCase() == true && parts[1].all { it.isLowerCase() }
        }
        if (binomial != null) return binomial
        val taxonAncestor = node.ancestorPath.asReversed()
            .mapNotNull { nodesById[it] }
            .firstOrNull { it.linnaeanRank != null }
        val rankTag = taxonAncestor?.linnaeanRank?.replaceFirstChar { it.titlecase(Locale.US) }
        return if (taxonAncestor != null && rankTag != null) {
            "${taxonAncestor.canonicalName} ($rankTag)"
        } else {
            node.canonicalName
        }
    }

    companion object {
        const val DATASET_ASSET_PATH = BuildConfig.CLASSIFICATION_INDEX_ASSET_PATH
        const val PINNED_RELEASE_VERSION = BuildConfig.CLASSIFICATION_INDEX_VERSION
        const val PINNED_SPEC_VERSION = BuildConfig.CLASSIFICATION_INDEX_SPEC_VERSION
        const val PINNED_SHA256 = BuildConfig.CLASSIFICATION_INDEX_SHA256

        private val jsonParser = Json {
            ignoreUnknownKeys = true
        }

        @Volatile
        private var cachedInstance: ClassificationIndex? = null

        fun getInstance(context: Context): ClassificationIndex {
            cachedInstance?.let { return it }
            synchronized(this) {
                cachedInstance?.let { return it }
                return fromAssets(context.applicationContext ?: context).also {
                    cachedInstance = it
                }
            }
        }

        fun fromAssets(
            context: Context,
            assetPath: String = DATASET_ASSET_PATH
        ): ClassificationIndex {
            val bytes = try {
                context.assets.open(assetPath).use { it.readBytes() }
            } catch (e: Exception) {
                throw ClassificationIndexException(
                    "Unable to open bundled WildDex Classification Index asset '$assetPath'.",
                    e
                )
            }
            return fromJsonBytes(
                bytes = bytes,
                expectedReleaseVersion = PINNED_RELEASE_VERSION,
                expectedSpecVersion = PINNED_SPEC_VERSION,
                expectedSha256 = PINNED_SHA256
            )
        }

        fun fromJsonBytes(
            bytes: ByteArray,
            expectedReleaseVersion: String = PINNED_RELEASE_VERSION,
            expectedSpecVersion: String = PINNED_SPEC_VERSION,
            expectedSha256: String = PINNED_SHA256
        ): ClassificationIndex {
            val actualSha256 = computeSha256(bytes)
            if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                throw ClassificationIndexException(
                    "WildDex Classification Index SHA-256 mismatch: expected '$expectedSha256', actual '$actualSha256'."
                )
            }
            val payload = try {
                jsonParser.decodeFromString<ClassificationDatasetPayload>(bytes.decodeToString())
            } catch (e: Exception) {
                throw ClassificationIndexException("Failed to decode WildDex Classification Index JSON.", e)
            }
            if (payload.metadata.specVersion != expectedSpecVersion) {
                throw ClassificationIndexException(
                    "WildDex Classification Index spec_version mismatch: expected '$expectedSpecVersion', actual '${payload.metadata.specVersion}'."
                )
            }
            return validateAndBuild(
                payload = payload,
                versionInfo = ClassificationIndexVersionInfo(
                    releaseVersion = expectedReleaseVersion,
                    specVersion = payload.metadata.specVersion,
                    sha256 = actualSha256,
                    generatedAt = payload.metadata.generatedAt
                )
            )
        }

        private fun validateAndBuild(
            payload: ClassificationDatasetPayload,
            versionInfo: ClassificationIndexVersionInfo
        ): ClassificationIndex {
            val counts = payload.metadata.counts
            if (payload.datasets.size != counts.datasets) {
                throw ClassificationIndexException("Dataset descriptor count mismatch: expected ${counts.datasets}, found ${payload.datasets.size}.")
            }
            if (payload.classificationNodes.size != counts.classificationNodes) {
                throw ClassificationIndexException("Classification node count mismatch: expected ${counts.classificationNodes}, found ${payload.classificationNodes.size}.")
            }
            if (payload.secondaryGroupings.size != counts.secondaryGroupings) {
                throw ClassificationIndexException("Secondary grouping count mismatch: expected ${counts.secondaryGroupings}, found ${payload.secondaryGroupings.size}.")
            }
            if (payload.nonTaxonomicAttributes.size != counts.nonTaxonomicAttributes) {
                throw ClassificationIndexException("Non-taxonomic attribute count mismatch: expected ${counts.nonTaxonomicAttributes}, found ${payload.nonTaxonomicAttributes.size}.")
            }
            if (payload.sourceMappings.size != counts.sourceMappings) {
                throw ClassificationIndexException("Source mapping count mismatch: expected ${counts.sourceMappings}, found ${payload.sourceMappings.size}.")
            }

            val datasetsById = LinkedHashMap<String, DatasetSourceSpec>(payload.datasets.size)
            for (ds in payload.datasets) {
                if (datasetsById.put(ds.sourceId, ds) != null) {
                    throw ClassificationIndexException("Duplicate dataset source_id '${ds.sourceId}'.")
                }
            }

            val nodesById = LinkedHashMap<String, ClassificationNode>(payload.classificationNodes.size)
            for (node in payload.classificationNodes) {
                if (nodesById.put(node.id, node) != null) {
                    throw ClassificationIndexException("Duplicate classification_node id '${node.id}'.")
                }
            }

            val secondaryGroupingsById = LinkedHashMap<String, SecondaryGrouping>(payload.secondaryGroupings.size)
            for (group in payload.secondaryGroupings) {
                if (secondaryGroupingsById.put(group.id, group) != null) {
                    throw ClassificationIndexException("Duplicate secondary_grouping id '${group.id}'.")
                }
            }

            val attributesById = LinkedHashMap<String, NonTaxonomicAttribute>(payload.nonTaxonomicAttributes.size)
            for (attr in payload.nonTaxonomicAttributes) {
                if (attributesById.put(attr.id, attr) != null) {
                    throw ClassificationIndexException("Duplicate non_taxonomic_attribute id '${attr.id}'.")
                }
                for (taxonId in attr.applicableTaxonIds) {
                    if (taxonId !in nodesById) {
                        throw ClassificationIndexException("Attribute '${attr.id}' references missing taxon '$taxonId'.")
                    }
                }
            }

            // Validate tree integrity & primary parent chain
            for (node in payload.classificationNodes) {
                if (node.ancestorPath.isEmpty()) {
                    throw ClassificationIndexException("Node '${node.id}' has empty ancestor_path.")
                }
                if (node.ancestorPath.last() != node.id) {
                    throw ClassificationIndexException("Node '${node.id}' ancestor_path must end with itself.")
                }
                if (node.depth != node.ancestorPath.size - 1) {
                    throw ClassificationIndexException("Node '${node.id}' depth=${node.depth} mismatches ancestor_path size=${node.ancestorPath.size}.")
                }
                for (ancId in node.ancestorPath) {
                    if (ancId !in nodesById) {
                        throw ClassificationIndexException("Node '${node.id}' references missing ancestor '$ancId'.")
                    }
                }
                val parentId = node.primaryParentId
                if (parentId == null) {
                    if (node.depth != 0) {
                        throw ClassificationIndexException("Non-root node '${node.id}' missing primary_parent_id.")
                    }
                } else {
                    if (parentId !in nodesById) {
                        throw ClassificationIndexException("Node '${node.id}' missing primary_parent_id '$parentId'.")
                    }
                    if (node.ancestorPath.size < 2 || node.ancestorPath[node.ancestorPath.size - 2] != parentId) {
                        throw ClassificationIndexException("Node '${node.id}' primary_parent_id '$parentId' disagrees with ancestor_path.")
                    }
                }
                for (edge in node.secondaryEdges) {
                    if (edge.targetId !in secondaryGroupingsById && edge.targetId !in nodesById) {
                        throw ClassificationIndexException("Node '${node.id}' secondary edge references missing target '${edge.targetId}'.")
                    }
                }
            }

            val mappingsBySourceAndIndex = LinkedHashMap<String, MutableMap<Int, SourceMappingRecord>>()
            val mappingsBySourceAndLabel = LinkedHashMap<String, MutableMap<String, MutableList<SourceMappingRecord>>>()
            val seenMappingIds = HashSet<String>(payload.sourceMappings.size)

            for (mapping in payload.sourceMappings) {
                if (!seenMappingIds.add(mapping.mappingId)) {
                    throw ClassificationIndexException("Duplicate mapping_id '${mapping.mappingId}'.")
                }
                if (mapping.sourceId !in datasetsById) {
                    throw ClassificationIndexException("Mapping '${mapping.mappingId}' references unknown source '${mapping.sourceId}'.")
                }
                val byIndex = mappingsBySourceAndIndex.getOrPut(mapping.sourceId) { HashMap() }
                if (byIndex.put(mapping.sourceIndex, mapping) != null) {
                    throw ClassificationIndexException("Duplicate (source_id=${mapping.sourceId}, source_index=${mapping.sourceIndex}).")
                }

                if (mapping.isExcluded) {
                    if (mapping.canonicalTargetId != null || mapping.candidateTargetIds.isNotEmpty()) {
                        throw ClassificationIndexException("Excluded mapping '${mapping.mappingId}' must not specify target IDs.")
                    }
                } else {
                    when (mapping.targetType) {
                        MappingTargetType.CLASSIFICATION_NODE -> {
                            if (mapping.candidateTargetIds.isEmpty()) {
                                throw ClassificationIndexException("Active node mapping '${mapping.mappingId}' has empty candidate_target_ids.")
                            }
                            for (tid in mapping.candidateTargetIds) {
                                if (tid !in nodesById) {
                                    throw ClassificationIndexException("Mapping '${mapping.mappingId}' candidate target '$tid' missing from classification_nodes.")
                                }
                            }
                            mapping.canonicalTargetId?.let { canonical ->
                                if (canonical !in nodesById || canonical !in mapping.candidateTargetIds) {
                                    throw ClassificationIndexException("Mapping '${mapping.mappingId}' canonical target '$canonical' invalid.")
                                }
                            }
                        }
                        MappingTargetType.ATTRIBUTE -> {
                            val attrId = mapping.canonicalTargetId
                                ?: throw ClassificationIndexException("Attribute mapping '${mapping.mappingId}' missing canonical_target_id.")
                            if (attrId !in attributesById) {
                                throw ClassificationIndexException("Attribute mapping '${mapping.mappingId}' target '$attrId' missing from non_taxonomic_attributes.")
                            }
                        }
                        null -> throw ClassificationIndexException("Active mapping '${mapping.mappingId}' missing target_type.")
                    }
                }

                val labelMap = mappingsBySourceAndLabel.getOrPut(mapping.sourceId) { HashMap() }
                val labelKeys = buildSet {
                    add(normalizeLookupKey(mapping.sourceLabel))
                    add(normalizeLookupKey(mapping.sourceLabel.substringBefore(",")))
                    mapping.sourceLabel.split(",").forEach { part ->
                        add(normalizeLookupKey(part))
                    }
                    mapping.sourceAltLabels.values.forEach { alt ->
                        add(normalizeLookupKey(alt))
                        alt.split(",").forEach { part -> add(normalizeLookupKey(part)) }
                    }
                }
                for (key in labelKeys) {
                    if (key.isNotBlank()) {
                        labelMap.getOrPut(key) { mutableListOf() }.add(mapping)
                    }
                }
            }

            val nodesByNormalizedNameOrSynonym = HashMap<String, MutableList<ClassificationNode>>()
            for (node in payload.classificationNodes) {
                val keys = buildSet {
                    add(normalizeLookupKey(node.canonicalName))
                    node.synonyms.forEach { add(normalizeLookupKey(it)) }
                }
                for (key in keys) {
                    if (key.isNotBlank()) {
                        nodesByNormalizedNameOrSynonym.getOrPut(key) { mutableListOf() }.add(node)
                    }
                }
            }

            return ClassificationIndex(
                versionInfo = versionInfo,
                metadata = payload.metadata,
                datasetsById = datasetsById,
                nodesById = nodesById,
                secondaryGroupingsById = secondaryGroupingsById,
                attributesById = attributesById,
                mappingsBySourceAndIndex = mappingsBySourceAndIndex,
                mappingsBySourceAndLabel = mappingsBySourceAndLabel,
                nodesByNormalizedNameOrSynonym = nodesByNormalizedNameOrSynonym
            )
        }

        internal fun normalizeLookupKey(raw: String): String =
            raw.trim()
                .lowercase(Locale.US)
                .replace('_', ' ')
                .replace(Regex("\\s+"), " ")

        private fun computeSha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
    }
}
