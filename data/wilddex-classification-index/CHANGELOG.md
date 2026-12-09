# Changelog

All notable changes to the **WildDex Classification Index** are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
uses [Semantic Versioning](https://semver.org/):

- **MAJOR** — incompatible changes to the dataset structure or to the taxonomy
  (renamed/removed node IDs, changed mapping semantics, changed section shape).
- **MINOR** — additive content: new nodes, new mappings, new sources, new optional fields.
- **PATCH** — documentation, metadata or schema corrections that do not change any mapping.

`metadata.spec_version` (currently `3.0`) tracks the *specification* the dataset was built to
and is independent of the repository release tag.

## Unreleased

Nothing yet.

## 0.1.0 — 2026-12-07

First publication of the WildDex Classification Index as a standalone, versioned dataset.

### Added

- `wilddex_animal_dataset.json` — the approved unified classification index
  (spec `3.0`, generated `2026-12-06T18:26:37Z`), byte-identical to the build artefact
  (sha256 `e8e2916e27c95fee2ff712f6e4cbc7f69f03ecbeef4642b3daa56882dad0472a`):
  - 2 source descriptors (`imagenet-1k`, `mlkit-image-labeling`)
  - 666 classification nodes (single rooted tree, root `wdx:node:animal`, max depth 12)
  - 7 secondary groupings and 3 non-taxonomic attributes
  - 1,430 source mappings (1,000 ImageNet + 430 ML Kit), including a 1,008-record
    exclusion ledger with categories, reasons and polysemy disclosures
- `wilddex_animal_dataset.schema.json` — JSON Schema (Draft 2020-12) describing the released
  file, including conditional rules for excluded records and composite splits.
- `README.md` — purpose, structure, record contracts, resolution semantics, usage examples.
- `SOURCES.md` — upstream sources, retrieval provenance, verification results, and the
  discrepancies found while preparing this repository (reported, not corrected).
- `DATA_LICENSES.md` — per-component licensing status, the full WordNet notice and
  disclaimer, attribution requirements and open legal items.
- `CHANGELOG.md` — this file.

### Dataset content notes for this version

- Active animal mappings: ImageNet **398**, ML Kit **24**.
- Mapping status totals: `verified` 399 · `curated_remediation` 11 ·
  `disambiguated_polysemous` 12 · `excluded` 1,008.
- Taxonomy: `biological_taxon` 610 · `classification_grouping` 48 · `taxon_variant` 8.
- WordNet reference declared as `omw-en:2.0 (Princeton WordNet 3.0)`; every synset identifier
  in the file was verified to resolve against that lexicon.

### Validation

31/31 publication checks passed on 2026-12-07 (schema conformance, counts re-derivation,
identifier uniqueness, referential integrity, exclusion-ledger invariants, tree invariants,
WordNet version consistency). Cross-source label verification: ML Kit 430/430 labels match
Google's documented label map; ImageNet mapping matches the upstream Gist on 1,000/1,000
synset ids and 999/1,000 labels.

### Known issues (documented, intentionally unchanged)

- ImageNet index `739` carries the upstream label typo `potter'ss wheel`
  (Gist: `potter's wheel`); the class is excluded, so no mapping is affected.
- ImageNet indices `134` and `517` share one upstream synset (`03126707-n`, machine crane);
  index `134` is remediated to `wdx:node:crane_bird` inside this dataset and index `517`
  remains excluded. Both records carry the explanation.
- Licensing of the ImageNet-derived class metadata and of the Francis Nielsen mapping Gist
  remains **unresolved**; see `DATA_LICENSES.md` §6.
