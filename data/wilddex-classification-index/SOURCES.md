# Sources and Provenance

This document records every upstream source used to build the WildDex Classification Index,
exactly what was taken from each, how and when it was retrieved, and how each claim was
verified at publication time.

Nothing else is distributed in this repository: **no ImageNet photographs, no ML Kit model
files or weights, no WordNet database files, and no upstream source files themselves.**

---

## Summary table

| # | Source | What this dataset uses | Licence status |
| --- | --- | --- | --- |
| A | ImageNet-1K / ILSVRC 2012 | Class labels, class indices, synset identifiers | **Unresolved** — see [`DATA_LICENSES.md`](DATA_LICENSES.md) |
| A2 | WekaDeeplearning4j IMAGENET class map (University of Waikato) | Alternate label strings (`source_alt_labels.md_label`, 397 records) | Repository carries GPL-3.0; page-level status not separately stated |
| B | Google ML Kit image labeling label map | The 430 label strings and their indices | Page content CC BY 4.0 (attribution required); model/weights **not** included |
| C | Princeton WordNet 3.0 (via Open Multilingual WordNet English 2.0) | Synset identifiers, lemmas, glosses | WordNet 3.0 licence — verified, notice reproduced in full |
| D | Francis Nielsen's ImageNet → WordNet Gist | ImageNet index → synset mapping (`raw_source_payload`) | **Unverified** — no explicit licence found |

---

## A. ImageNet-1K (ILSVRC 2012)

- **Original dataset:** ImageNet / ILSVRC 2012.
- **Official site:** <https://www.image-net.org/>
- **Official download and usage terms:** <https://www.image-net.org/download>
  (access agreement: <https://image-net.org/accessagreement>)

### What this dataset uses

- The 1,000 class labels, their `0..999` indices, and the WordNet synset identifier/URI that
  each class maps to — carried in `source_mappings[]` (`source_id: "imagenet-1k"`) and
  `raw_source_payload.upstream_synset_id` / `upstream_uri`.
- **No ImageNet photographs are included**, and no ImageNet image metadata (bounding boxes,
  verification flags, synset hierarchy files) is included.

### Retrieval provenance

| Artefact in the development repository | Retrieved from | Date |
| --- | --- | --- |
| `imagenet_label_to_wordnet_synset.json` (1,000 entries) | Derived from Francis Nielsen's Gist (source **D** below) | 2026-12-05 |
| `IMAGENET 1000 Class List.md` (1,000 rows) | [WekaDeeplearning4j IMAGENET class map](https://deeplearning.cms.waikato.ac.nz/user-guide/class-maps/IMAGENET/) (source **A2**) | 2026-12-05 |

### Verification performed at publication (2026-12-07)

- The Gist's raw `imagenet_label_to_wordnet_synset.txt` was re-fetched and compared entry by
  entry with the mapping used to build the dataset: **999/1,000 labels identical, 1,000/1,000
  synset identifiers identical, 1,000/1,000 URIs identical.** The single label difference is
  documented under *Known discrepancies* below.
- The Waikato class-map page was re-fetched: 1,000 rows; the 397 `md_label` alternate labels
  in the dataset match it **verbatim (0 differences)**.
- All 1,000 `upstream_uri` values are `http://wordnet-rdf.princeton.edu/wn30/<synset>` URIs,
  i.e. they declare **WordNet 3.0**.
- `https://www.image-net.org/` was **not reachable from the publication environment**
  (connection refused) on 2026-12-07, so ImageNet's own terms page could not be re-read
  directly. The terms described in [`DATA_LICENSES.md`](DATA_LICENSES.md) are taken from
  widely mirrored copies of the ImageNet access agreement and should be re-verified against
  the official page before relying on them commercially.

### Scope note

The dataset's role w.r.t. ImageNet is to **re-express ImageNet's class vocabulary inside a
canonical animal taxonomy**. It does not redistribute ImageNet as a dataset.

## A2. WekaDeeplearning4j IMAGENET class map (retrieval/reference source)

- **URL:** <https://deeplearning.cms.waikato.ac.nz/user-guide/class-maps/IMAGENET/>
- **Project repository:** <https://github.com/Waikato/wekaDeeplearning4j>
- **Role:** *retrieval/reference source only.* This is a class-map table published by the
  University of Waikato's WekaDeeplearning4j project. **It is not the original owner of
  ImageNet**, and nothing here should be read as ImageNet licensing by another name.

### What this dataset uses

- The label text for the 397 records that carry `source_alt_labels.md_label` — used as a
  human-readable cross-check against the primary label string.

### Verification performed at publication (2026-12-07)

- Page re-fetched (1,000 rows). All 397 `md_label` values match the page exactly.
- The dataset's *primary* ImageNet labels differ from this page at 16 indices: 14 are
  truncation/OCR artefacts present on the page itself (trailing quotes and dropped
  characters), plus index 134 and index 739 (see *Known discrepancies*).
- Repository licence reported by the GitHub API: **GPL-3.0**. The documentation page does not
  state a separate licence for the class-map table, so the table's own licensing status is
  recorded as *not separately stated* rather than assumed.

## B. Google ML Kit Image Labeling

- **Google documentation (label map):** <https://developers.google.com/ml-kit/vision/image-labeling/label-map>
- **Page state:** "ML Kit image labeling: Labels for default model", last updated 2024-07-10.

### What this dataset uses

- The **label strings and their indices** for the default (400+) image-labeling model, carried
  in `source_mappings[]` with `source_id: "mlkit-image-labeling"` (430 records).
- **The ML Kit model itself — its files, architecture and weights — is not included** in this
  repository, and nothing here is derived from running the model. Only the published label
  vocabulary is used.

### Retrieval provenance

- Label list retrieved into the development repository as `MLKIT Classes.md` on **2026-12-06**.

### Verification performed at publication (2026-12-07)

- The label-map page was re-fetched and its table parsed: **430 labels**, indices `0..446`
  with gaps.
- Compared against the dataset: **430/430 indices present, 430/430 label strings identical,
  0 extra labels on the page, 0 missing from the dataset.**

### Attribution / licence

Per the page footer: *"Except as otherwise noted, the content of this page is licensed under
the Creative Commons Attribution 4.0 License, and code samples are licensed under the Apache
2.0 License."* Attribution requirements are recorded in
[`DATA_LICENSES.md`](DATA_LICENSES.md#b-ml-kit-image-labeling). Google's own terms govern the
ML Kit SDK and model; those are not engaged by this repository because no model artefact is
distributed.

## C. WordNet (Princeton WordNet 3.0 via Open Multilingual WordNet English 2.0)

- **WordNet home / licence:** <https://wordnet.princeton.edu/license-and-commercial-use>
- **Lexicon used:** Open Multilingual WordNet English, specifier `omw-en:2.0`
  (<https://github.com/omwn/omw-data>), loaded through the Python `wn` package (v1.1.1).
- **Declared in the dataset:** `metadata.wordnet_reference`
  = `"omw-en:2.0 (Princeton WordNet 3.0)"`.

### What this dataset uses

- Synset **identifiers** and `wn30` **URIs**, lemma lists (`synonyms`, `alternative_synsets.lemmas`)
  and **glosses** (`definition`, `alternative_synsets.gloss`) for the taxonomy nodes,
  secondary groupings, attributes, and polysemy disclosures.
- **The WordNet database files themselves are not distributed.**

### Version consistency check (performed 2026-12-07)

The instruction not to conflate WordNet 3.0 with Open Multilingual WordNet 2.0 was checked
directly rather than assumed:

| Check | Result |
| --- | --- |
| Installed lexicon specifier | `omw-en:2.0` (OMW **package** version 2.0) |
| Installed lexicon label | *"OMW English Wordnet based on WordNet-3.0"* |
| Installed lexicon licence field | `<https://wordnet.princeton.edu/license-and-commercial-use>` |
| Upstream URIs embedded in the dataset | all `…/wn30/…` → declare **Princeton WordNet 3.0** |
| Distinct synset ids in the dataset | all resolve against `omw-en:2.0` (0 missing) |
| Identifier form | 8-digit offset + `-n` (WordNet noun offsets) |

Conclusion: the declared reference and the actual identifiers are **consistent**. The two
version numbers mean different things — `omw-en:2.0` is the OMW *packaging* version, not a
WordNet release; the English content underneath is WordNet 3.0 — which is why the dataset
records both. This repository does **not** claim that OMW 2.0 and WordNet 2.0 are the same
thing, and no WordNet 2.0 identifiers appear in the data.

## D. Francis Nielsen's ImageNet / WordNet mapping (Gist)

- **Reference used during development:**
  <https://gist.github.com/fnielsen/4a5c94eaa6dcdf29b7a62d886f540372>
- **File:** `imagenet_label_to_wordnet_synset.txt` (Python dict literal, 1,000 entries)
- **Author:** GitHub user `fnielsen`.

### Role

**Development reference / retrieval source** for the ImageNet index → WordNet synset mapping
that became `raw_source_payload.upstream_synset_id` / `upstream_uri` on all 1,000 ImageNet
mapping records.

### Licence status: **unverified**

- The Gist page exposes **no LICENSE file and no licence statement** (checked 2026-12-07).
- Public accessibility and popularity (30 stars) do **not** confer an open licence; absence of
  a licence means "all rights reserved" by default.
- Its contents are **not** Princeton University material and must not be attributed to
  Princeton, notwithstanding the `wordnet-rdf.princeton.edu` URIs *inside* the file (those
  URIs point at Princeton's WordNet RDF representation and identify the synsets, not the
  authorship of the mapping table).

### Verification performed at publication (2026-12-07)

- Raw file re-fetched and diffed against the mapping used for the dataset: synset ids and
  URIs identical for all 1,000 entries; 999/1,000 labels identical (see below).

---

## Known discrepancies (reported, not silently corrected)

These were found while preparing this repository. **Nothing in the released dataset was
changed**; the dataset is byte-identical to the approved build artefact
(sha256 `e8e2916e27c95fee2ff712f6e4cbc7f69f03ecbeef4642b3daa56882dad0472a`).

1. **Index 739 label typo.** The dataset carries `potter'ss wheel` (double *s*) as the
   ImageNet label for index 739; the upstream Gist has `potter's wheel`. The typo exists in
   the development source file and was preserved because the dataset's source of truth must
   not be edited during publication. The class is excluded either way
   (`plain_excluded` — not a descendant of `animal.n.01`), so no mapping is affected.
2. **Index 134 / 517 duplicate upstream synset.** Both indices map upstream to
   `03126707-n` (the lifting-machine sense of *crane*), while index 134 is the bird crane.
   The released dataset already contains the approved remediation: index 134 →
   `wdx:node:crane_bird` with `mapping_status: curated_remediation` and a `curation_note`
   explaining the fix; index 517 remains excluded. This is a documented property of the
   dataset, not a defect introduced here.
3. **16 label differences between the two ImageNet label sources.** 14 are OCR/truncation
   artefacts on the Waikato page, plus indices 134 and 739 above. Both variants are retained
   (`source_label` vs `source_alt_labels.md_label`).
4. **Development-repository documentation errors (outside this repository).** The internal
   structure note `okf/references/wilddex-dataset-structure.md` states "All **14** keys" for
   `classification_nodes[]` (the file actually has **16** keys per node) and
   "`ancestor_path` … lengths **1–14** (max depth **13**)" (actual: lengths **1–13**, max
   depth **12**). The released JSON and its schema are correct; only that prose note is wrong.
   Reported here rather than edited, because the note lives in the development repository.
5. **ImageNet's official terms page was unreachable** from the publication environment on
   2026-12-07 (connection refused), so the ImageNet terms quoted in
   [`DATA_LICENSES.md`](DATA_LICENSES.md) come from mirrored copies and remain to be
   re-verified at the source.

## Validation performed at publication

Run against the files in this repository on 2026-12-07 (Python 3.14, `jsonschema` 4.19.2,
`wn` 1.1.1 with `omw-en:2.0` installed):

**31/31 checks passed**, covering:

1. the schema is a valid Draft 2020-12 schema, and the dataset validates against it;
2. top-level shape is exactly the six declared sections;
3. `metadata.counts` re-derives exactly from the arrays (2 / 666 / 7 / 3 / 1,430; ImageNet
   1,000 with 398 active; ML Kit 430 with 24 active);
4. identifier uniqueness (nodes, groupings, attributes, mappings) and
   `mapping_id == "<source_id>:<source_index>"`;
5. source partitions: ImageNet is exactly indices `0..999`; ML Kit has 430 records;
6. referential integrity: every `primary_parent_id`, `secondary_edges.target_id`,
   `applicable_taxon_ids`, `canonical_target_id` and `candidate_target_ids` resolves;
7. exclusion ledger invariants (excluded ⇔ `mapping_relation: excluded`, category + reason
   present on exactly those records, absent elsewhere, non-excluded records always resolve to
   a target or candidates);
8. tree invariants: single root `wdx:node:animal`, `ancestor_path` extends the parent's path,
   `depth == len(ancestor_path) - 1`, hierarchy acyclic, every node reaches the root;
9. WordNet consistency: every synset id uses the 8-digit offset form, every node URI is a
   `wn30` URI, and **every synset id in the file resolves in `omw-en:2.0`**;
10. `metadata.wordnet_reference` declares both the package and the WordNet release.

Cross-source label verification (against live upstream pages) is reported per source above.
