package com.example.data.classification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ScoreType {
    @SerialName("multiclass_softmax")
    MULTICLASS_SOFTMAX,

    @SerialName("multilabel_sigmoid")
    MULTILABEL_SIGMOID
}

@Serializable
enum class ResolutionEligibility {
    @SerialName("eligible")
    ELIGIBLE,

    @SerialName("broad_class_fallback")
    BROAD_CLASS_FALLBACK,

    @SerialName("structural_only")
    STRUCTURAL_ONLY,

    @SerialName("ineligible_root")
    INELIGIBLE_ROOT;

    val isResolvableToUser: Boolean
        get() = this == ELIGIBLE || this == BROAD_CLASS_FALLBACK
}

@Serializable
enum class ClassificationType {
    @SerialName("biological_taxon")
    BIOLOGICAL_TAXON,

    @SerialName("classification_grouping")
    CLASSIFICATION_GROUPING,

    @SerialName("taxon_variant")
    TAXON_VARIANT
}

@Serializable
enum class GranularityLevel {
    @SerialName("root")
    ROOT,

    @SerialName("major_division")
    MAJOR_DIVISION,

    @SerialName("major_class")
    MAJOR_CLASS,

    @SerialName("intermediate_clade")
    INTERMEDIATE_CLADE,

    @SerialName("family_or_group")
    FAMILY_OR_GROUP,

    @SerialName("genus_or_species")
    GENUS_OR_SPECIES,

    @SerialName("breed_or_variant")
    BREED_OR_VARIANT
}

@Serializable
enum class MappingTargetType {
    @SerialName("classification_node")
    CLASSIFICATION_NODE,

    @SerialName("attribute")
    ATTRIBUTE
}

@Serializable
enum class MappingRelation {
    @SerialName("exact")
    EXACT,

    @SerialName("composite_split")
    COMPOSITE_SPLIT,

    @SerialName("excluded")
    EXCLUDED
}

@Serializable
enum class MappingStatus {
    @SerialName("verified")
    VERIFIED,

    @SerialName("curated_remediation")
    CURATED_REMEDIATION,

    @SerialName("disambiguated_polysemous")
    DISAMBIGUATED_POLYSEMOUS,

    @SerialName("excluded")
    EXCLUDED
}

@Serializable
data class ClassificationDatasetPayload(
    val metadata: DatasetMetadata,
    val datasets: List<DatasetSourceSpec>,
    @SerialName("classification_nodes")
    val classificationNodes: List<ClassificationNode>,
    @SerialName("secondary_groupings")
    val secondaryGroupings: List<SecondaryGrouping> = emptyList(),
    @SerialName("non_taxonomic_attributes")
    val nonTaxonomicAttributes: List<NonTaxonomicAttribute> = emptyList(),
    @SerialName("source_mappings")
    val sourceMappings: List<SourceMappingRecord>
)

@Serializable
data class DatasetMetadata(
    val title: String,
    @SerialName("spec_version")
    val specVersion: String,
    @SerialName("generated_at")
    val generatedAt: String,
    @SerialName("wordnet_reference")
    val wordnetReference: String,
    val counts: DatasetCounts
)

@Serializable
data class DatasetCounts(
    val datasets: Int,
    @SerialName("classification_nodes")
    val classificationNodes: Int,
    @SerialName("secondary_groupings")
    val secondaryGroupings: Int,
    @SerialName("non_taxonomic_attributes")
    val nonTaxonomicAttributes: Int,
    @SerialName("source_mappings")
    val sourceMappings: Int,
    @SerialName("imagenet_mappings")
    val imagenetMappings: Int,
    @SerialName("imagenet_active_animal_mappings")
    val imagenetActiveAnimalMappings: Int,
    @SerialName("mlkit_mappings")
    val mlkitMappings: Int,
    @SerialName("mlkit_active_animal_mappings")
    val mlkitActiveAnimalMappings: Int
)

@Serializable
data class DatasetSourceSpec(
    @SerialName("source_id")
    val sourceId: String,
    @SerialName("display_name")
    val displayName: String,
    @SerialName("source_version")
    val sourceVersion: String,
    @SerialName("score_type")
    val scoreType: ScoreType,
    @SerialName("resolution_config")
    val resolutionConfig: ResolutionConfig
)

@Serializable
data class ResolutionConfig(
    @SerialName("min_confidence_threshold")
    val minConfidenceThreshold: Float,
    @SerialName("score_normalization")
    val scoreNormalization: String,
    @SerialName("outlier_drop_ratio")
    val outlierDropRatio: Float
)

@Serializable
data class ClassificationNode(
    val id: String,
    @SerialName("canonical_name")
    val canonicalName: String,
    val synonyms: List<String> = emptyList(),
    val definition: String = "",
    @SerialName("classification_type")
    val classificationType: ClassificationType,
    @SerialName("granularity_level")
    val granularityLevel: GranularityLevel,
    @SerialName("linnaean_rank")
    val linnaeanRank: String? = null,
    @SerialName("rank_authority")
    val rankAuthority: String? = null,
    @SerialName("resolution_eligibility")
    val resolutionEligibility: ResolutionEligibility,
    @SerialName("primary_parent_id")
    val primaryParentId: String? = null,
    @SerialName("secondary_edges")
    val secondaryEdges: List<SecondaryEdge> = emptyList(),
    @SerialName("ancestor_path")
    val ancestorPath: List<String> = emptyList(),
    val depth: Int,
    val facets: NodeFacets = NodeFacets(),
    @SerialName("external_ids")
    val externalIds: ExternalTaxonIds = ExternalTaxonIds()
)

@Serializable
data class SecondaryEdge(
    @SerialName("target_id")
    val targetId: String,
    @SerialName("edge_type")
    val edgeType: String,
    @SerialName("wordnet_synset_id")
    val wordnetSynsetId: String? = null,
    @SerialName("is_active_edge")
    val isActiveEdge: Boolean = false
)

@Serializable
data class NodeFacets(
    val extinct: Boolean = false,
    val domesticated: Boolean = false,
    @SerialName("life_stage")
    val lifeStage: String? = null,
    val maturity: String? = null,
    val sex: String? = null,
    @SerialName("coat_color")
    val coatColor: String? = null
)

@Serializable
data class ExternalTaxonIds(
    @SerialName("wordnet_synset_id")
    val wordnetSynsetId: String? = null,
    @SerialName("wordnet_uri")
    val wordnetUri: String? = null,
    @SerialName("ncbi_taxon_id")
    val ncbiTaxonId: Long? = null,
    @SerialName("gbif_taxon_key")
    val gbifTaxonKey: Long? = null,
    @SerialName("iucn_taxon_id")
    val iucnTaxonId: Long? = null
)

@Serializable
data class SecondaryGrouping(
    val id: String,
    @SerialName("canonical_name")
    val canonicalName: String,
    @SerialName("grouping_kind")
    val groupingKind: String,
    @SerialName("wordnet_synset_id")
    val wordnetSynsetId: String? = null,
    val rationale: String = ""
)

@Serializable
data class NonTaxonomicAttribute(
    val id: String,
    @SerialName("canonical_name")
    val canonicalName: String,
    @SerialName("attribute_kind")
    val attributeKind: String,
    val definition: String = "",
    @SerialName("applicable_taxon_ids")
    val applicableTaxonIds: List<String> = emptyList(),
    @SerialName("wordnet_synset_id")
    val wordnetSynsetId: String? = null
)

@Serializable
data class SourceMappingRecord(
    @SerialName("mapping_id")
    val mappingId: String,
    @SerialName("source_id")
    val sourceId: String,
    @SerialName("source_index")
    val sourceIndex: Int,
    @SerialName("source_label")
    val sourceLabel: String,
    @SerialName("source_alt_labels")
    val sourceAltLabels: Map<String, String> = emptyMap(),
    @SerialName("target_type")
    val targetType: MappingTargetType? = null,
    @SerialName("canonical_target_id")
    val canonicalTargetId: String? = null,
    @SerialName("candidate_target_ids")
    val candidateTargetIds: List<String> = emptyList(),
    @SerialName("mapping_relation")
    val mappingRelation: MappingRelation,
    @SerialName("mapping_status")
    val mappingStatus: MappingStatus,
    @SerialName("exclusion_category")
    val exclusionCategory: String? = null,
    @SerialName("exclusion_reason")
    val exclusionReason: String? = null
) {
    val isExcluded: Boolean
        get() = mappingStatus == MappingStatus.EXCLUDED || mappingRelation == MappingRelation.EXCLUDED
}

data class ClassificationIndexVersionInfo(
    val releaseVersion: String,
    val specVersion: String,
    val sha256: String,
    val generatedAt: String
)

class ClassificationIndexException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)
