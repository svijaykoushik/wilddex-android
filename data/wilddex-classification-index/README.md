# WildDex Classification Index

A versioned, machine-readable **animal classification index** that resolves labels from two
image-classification sources — **ImageNet-1K** and **ML Kit Image Labeling** — onto a single
canonical animal taxonomy, with a documented, auditable record for *every* source label,
including the labels that were deliberately excluded.

This repository is a **data distribution repository**. It contains the released dataset, its
JSON Schema, and the documentation needed to understand, cite, validate and redistribute it.
It contains no generation scripts, no extraction tooling, and no application code.

- **Dataset file:** [`wilddex_animal_dataset.json`](wilddex_animal_dataset.json)
- **Schema:** [`wilddex_animal_dataset.schema.json`](wilddex_animal_dataset.schema.json)
- **Sources & provenance:** [`SOURCES.md`](SOURCES.md)
- **Licensing:** [`DATA_LICENSES.md`](DATA_LICENSES.md) *(read before redistributing)*
- **Versions:** [`CHANGELOG.md`](CHANGELOG.md)

---

## 1. Why this dataset exists

Image classifiers emit labels from incompatible vocabularies: ImageNet-1K emits 1,000
synset-derived class names, ML Kit emits 430 free-form labels. Neither vocabulary is itself a
taxonomy — neither tells you that *basset hound* is a *hound*, or that *pomacentridae* is a fish.

The WildDex Classification Index supplies that missing layer:

1. a **canonical animal hierarchy** (666 nodes, single rooted tree, root `wdx:node:animal`),
2. a **mapping record for every source label** (1,430 records) saying where that label
   resolves — to a node, to a non-taxonomic attribute, or nowhere at all,
3. an **exclusion ledger** documenting *why* non-animal labels were not mapped, and
4. **polysemy disclosures** recording when an excluded label also has a legitimate animal sense.

## 2. Repository contents

| File | Purpose |
| --- | --- |
| `wilddex_animal_dataset.json` | The released dataset (spec `3.0`). Byte-identical to the approved build artefact. |
| `wilddex_animal_dataset.schema.json` | JSON Schema (Draft 2020-12) for the dataset file. |
| `README.md` | This document: purpose, structure, usage. |
| `SOURCES.md` | Upstream sources, what was taken from each, and how each was verified. |
| `DATA_LICENSES.md` | Per-component licensing status, attribution requirements, unresolved questions. |
| `CHANGELOG.md` | Dataset version history (Keep a Changelog format). |

**Deliberately not included:** dataset-generation and extraction scripts, migration or
one-off transformation scripts, development utilities, intermediate JSON exports, research
notes, visualiser output, the WildDex Android application source, and any local configuration
or credentials.

## 3. Dataset at a glance

All counts below are declared in `metadata.counts` and were re-derived from the arrays during
publication validation; they match exactly.

| Section | Count | Notes |
| --- | ---: | --- |
| `datasets` | 2 | Source descriptors: `imagenet-1k`, `mlkit-image-labeling` |
| `classification_nodes` | 666 | Canonical taxonomy; single rooted tree, max depth 12 |
| `secondary_groupings` | 7 | Cross-cutting role / polyphyletic buckets (4 + 3) |
| `non_taxonomic_attributes` | 3 | `pet` (role), `larva` (life stage), `tusker` (trait) |
| `source_mappings` | 1,430 | 1,000 ImageNet + 430 ML Kit |

### Mapping status breakdown

| `mapping_status` | `mapping_relation` | Count |
| --- | --- | ---: |
| `verified` | `exact` | 399 |
| `curated_remediation` | `exact` | 9 |
| `curated_remediation` | `composite_split` | 2 |
| `disambiguated_polysemous` | `exact` | 12 |
| `excluded` | `excluded` | 1,008 |

Active (non-excluded) animal mappings: **ImageNet 398**, **ML Kit 24**.

### Taxonomy composition

| `classification_type` | Count | | `granularity_level` | Count |
| --- | ---: | --- | --- | ---: |
| `biological_taxon` | 610 | | `genus_or_species` | 271 |
| `classification_grouping` | 48 | | `family_or_group` | 149 |
| `taxon_variant` | 8 | | `breed_or_variant` | 132 |
| | | | `intermediate_clade` | 99 |
| | | | `major_class` | 11 |
| | | | `major_division` | 3 |
| | | | `root` | 1 |

`resolution_eligibility`: `eligible` 639 · `structural_only` 12 · `broad_class_fallback` 11 ·
`ineligible_root` 4. Curation: `canonical` 650 · `curated_override` 16.
WordNet identifiers are present on 664 of 666 nodes; Linnaean ranks (all `NCBI`-authoritative)
are present on 39 nodes.

### Exclusion ledger (1,008 records, ~71% of `source_mappings`)

`plain_excluded` 875 · `animal_associated_objects_and_anatomy` 49 · `unmapped_other` 27 ·
`info_gloss_and_taxonomic_homonyms` 15 · `human_person_classes` 15 ·
`animal_derived_products_and_foods` 13 · `rejected_manual_review` 10 ·
`false_positive_homonyms` 4. Every excluded record carries a category and a free-text reason
(93 distinct reasons); 13 records additionally carry a `polysemy_disclosure`.

## 4. Structure

```jsonc
{
  "metadata":                 { … },   // title, spec_version, generated_at, wordnet_reference, counts
  "datasets":                 [ … ],   // 2 source descriptors + resolution thresholds
  "classification_nodes":     [ … ],   // 666 canonical taxonomy nodes
  "secondary_groupings":      [ … ],   // 7 cross-cutting groupings
  "non_taxonomic_attributes": [ … ],   // 3 non-taxon label targets
  "source_mappings":          [ … ]    // 1,430 label → target resolution records
}
```

### Key record contracts

**`classification_nodes[]`** — 16 keys per node:

- `id` (`wdx:node:<slug>`), `canonical_name`, `synonyms`, `definition`
- `classification_type`, `granularity_level`, `resolution_eligibility`
- `linnaean_rank` / `rank_authority` (null unless the node carries a rank; both null for
  `classification_grouping` and `taxon_variant` nodes)
- `primary_parent_id` (null only on the root), `secondary_edges[]`, `ancestor_path[]`, `depth`
- `facets` — always `extinct` and `domesticated`; 8 nodes additionally carry `sex`,
  `maturity`, `life_stage` or `coat_color`
- `external_ids` — `wordnet_synset_id`, `wordnet_uri`, `ncbi_taxon_id`, `gbif_taxon_key`,
  `iucn_taxon_id` (GBIF/IUCN are null throughout; NCBI is populated on 2 nodes)
- `curation` — `status` (`canonical` 650 / `curated_override` 16); overrides add `authority`
  and `rationale`, and 14 overrides record `wordnet_original_parent_id`

**`secondary_groupings[]`** — `id` (`wdx:group:<slug>`), `canonical_name`, `grouping_kind`
(`wordnet_role_parent` / `polyphyletic_grouping`), `rationale`, `wordnet_synset_id`. Nodes
reach these via `secondary_edges`, never via `primary_parent_id`, so the primary hierarchy
stays a tree.

**`non_taxonomic_attributes[]`** — `id` (`wdx:attr:<slug>`), `canonical_name`,
`attribute_kind` (`functional_role` / `life_stage` / `morphological_trait`), `definition`,
`applicable_taxon_ids[]`, `wordnet_synset_id`. Source labels can resolve here with
`target_type: "attribute"`.

**`source_mappings[]`** — always-present keys: `mapping_id` (`"<source_id>:<source_index>"`),
`source_id`, `source_index`, `source_label`, `source_alt_labels`, `target_type`,
`canonical_target_id`, `candidate_target_ids`, `mapping_relation`, `mapping_status`,
`polysemy_disclosure`, `raw_source_payload`; plus `exclusion_category` + `exclusion_reason`
on exactly the excluded records, and `curation_note` on 6 records.

### Cross-reference graph

```text
datasets[].source_id                          ──< source_mappings.source_id
source_mappings.canonical_target_id           ──> classification_nodes.id   (target_type = "classification_node")
                                               └─> non_taxonomic_attributes.id (target_type = "attribute")
classification_nodes.primary_parent_id        ──> classification_nodes.id   (root = wdx:node:animal)
classification_nodes.secondary_edges.target_id──> secondary_groupings.id    (or another node)
non_taxonomic_attributes.applicable_taxon_ids──> classification_nodes.id
```

### Source-specific payload (`raw_source_payload`)

- **ImageNet-1K:** `upstream_synset_id` + `upstream_uri` on all 1,000 records (Pointing to
  `http://wordnet-rdf.princeton.edu/wn30/…`); `wordnet_shortest_category` on 396,
  `wordnet_subgroup` on 394.
- **ML Kit:** `mlkit_review_bucket` on 406 (all excluded labels); `wordnet_synset_id` +
  `upstream_mapping_status` on 22; `wordnet_shortest_category` on 20;
  `promoted_from_manual_review` on 2.

## 5. Resolution semantics

| | ImageNet-1K | ML Kit Image Labeling |
| --- | --- | --- |
| Score type | `multiclass_softmax` (single label) | `multilabel_sigmoid` (multi-label) |
| Min confidence | 0.15 | 0.50 |
| Score normalisation | `identity` | `identity` |
| Outlier drop ratio | 0.25 | 0.25 |
| Active animal mappings | 398 | 24 |

- **Composite splits** (2 records): one source label maps to two candidate nodes and no single
  canonical target (`canonical_target_id: null`, `candidate_target_ids` length ≥ 2).
- **Polysemy disclosure** (13 records): the chosen sense is justified in `mapping_rationale`,
  and the competing non-animal senses are listed in `alternative_synsets` with
  `under_animal` (`NONE` / `FULL`) and `is_person` flags.
- **Excluded labels** are retained in full rather than dropped, so downstream consumers can
  see exactly what was rejected and why.

## 6. Usage

Load and query the dataset (any JSON library works):

```python
import json

data = json.load(open("wilddex_animal_dataset.json", encoding="utf-8"))

nodes = {n["id"]: n for n in data["classification_nodes"]}
by_source = {}
for m in data["source_mappings"]:
    by_source.setdefault(m["source_id"], {})[m["source_index"]] = m

# Where does ImageNet class 161 resolve?
m = by_source["imagenet-1k"][161]
print(m["source_label"], "->", m["canonical_target_id"], m["mapping_status"])

# Walk the taxonomy from a node to the root
nid = m["canonical_target_id"]
while nid:
    print("  " * nodes[nid]["depth"], nodes[nid]["canonical_name"])
    nid = nodes[nid]["primary_parent_id"]
```

Validate against the schema:

```bash
pip install jsonschema
python3 -c "
import json
from jsonschema import validate
schema = json.load(open('wilddex_animal_dataset.schema.json'))
data   = json.load(open('wilddex_animal_dataset.json'))
validate(instance=data, schema=schema)
print('dataset conforms to schema')
"
```

The schema is structural: referential integrity (parent/child/target resolution, acyclicity,
count agreement) is verified separately by the publication validation described in
[`SOURCES.md`](SOURCES.md#validation-performed-at-publication).

## 7. WordNet reference

`metadata.wordnet_reference` reads `omw-en:2.0 (Princeton WordNet 3.0)`. Both halves are
stated deliberately and are **not** interchangeable:

- `omw-en:2.0` is the *Open Multilingual WordNet English* package version installed when the
  dataset was built. Its lexicon label is *"OMW English Wordnet based on WordNet-3.0"*.
- *Princeton WordNet 3.0* is the release the English offsets and glosses derive from, as also
  declared by the upstream URIs (`…/wn30/…`) carried in the dataset.

All 1,000+ distinct synset identifiers in the file were verified to resolve against the
installed `omw-en:2.0` lexicon at publication time. See
[`DATA_LICENSES.md`](DATA_LICENSES.md#wordnet) for the required copyright notice and
disclaimer, which are reproduced there in full.

## 8. Versioning

Dataset versions follow [Semantic Versioning](https://semver.org/):
`MAJOR` for incompatible structure or taxonomy changes, `MINOR` for additive content
(new nodes, new mappings, new sources), `PATCH` for documentation or metadata corrections
that do not change mappings. `metadata.spec_version` (`3.0`) tracks the *specification* the
dataset was built to, independently of the repository release tag.

The first release of this repository is **`v0.1.0`** (see [`CHANGELOG.md`](CHANGELOG.md)).

## 9. Licensing — read this first

**This dataset does not carry a single blanket licence.** It mixes original WildDex curation
with content derived from four upstream sources whose redistribution terms differ, and one of
those (the ImageNet-derived class metadata) has an **unresolved** redistribution question.

- Components with verified licences (WordNet; ML Kit label-map page content) are documented
  with their required notices.
- Components whose redistribution rights remain unresolved (ImageNet-derived class metadata;
  the Francis Nielsen mapping Gist) are documented as unresolved.
- No CC0 / public-domain claim is made for the dataset as a whole, and no claim of
  unrestricted commercial reuse is made while the upstream questions remain open.

Full per-component detail, attribution requirements and open items:
[`DATA_LICENSES.md`](DATA_LICENSES.md).

## 10. Provenance

Upstream sources, exactly what was taken from each, retrieval dates and verification results
are recorded in [`SOURCES.md`](SOURCES.md). In summary:

| Upstream source | What this dataset uses | Role |
| --- | --- | --- |
| ImageNet-1K / ILSVRC 2012 ([image-net.org](https://www.image-net.org/)) | Class labels, indices, synset identifiers | Original dataset |
| [WekaDeeplearning4j IMAGENET class map](https://deeplearning.cms.waikato.ac.nz/user-guide/class-maps/IMAGENET/) | Label list used as an alternate-label reference | Retrieval/reference source (not the owner of ImageNet) |
| [Francis Nielsen's Gist](https://gist.github.com/fnielsen/4a5c94eaa6dcdf29b7a62d886f540372) | ImageNet index → WordNet synset mapping | Development reference |
| [ML Kit label map](https://developers.google.com/ml-kit/vision/image-labeling/label-map) | The 430 documented label strings and indices | Source vocabulary |
| Princeton WordNet 3.0 via [Open Multilingual WordNet English 2.0](https://github.com/omwn/omw-data) | Synset identifiers, lemmas, glosses | Lexical base |

**No ImageNet photographs, no ML Kit model files or weights, and no WordNet database files
are distributed in this repository** — only labels, identifiers, mappings and gloss text as
described above.
