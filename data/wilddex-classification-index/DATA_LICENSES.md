# Data Licences and Attribution

**Read this file before redistributing, redistributing-with-modifications, or building a
commercial product on this dataset.**

This repository does **not** carry a single blanket licence. The released file mixes original
WildDex-authored curation with material derived from four upstream sources whose terms differ
— and for two of those, redistribution rights are **not** settled. This document separates
those components honestly rather than smoothing them into one claim.

---

## 1. Principles used in this file

1. **No blanket licence.** Nothing here asserts CC0, public domain, or "free for any use" for
   the dataset as a whole.
2. **No commercial-use claim.** This repository does not claim that the complete dataset is
   commercially reusable while the upstream questions in §3 and §6 remain open.
3. **No silent omission.** Every upstream source used is named, including the ones whose
   licensing could not be verified.
4. **Uncertainty is stated as uncertainty.** Where a status could not be established, it is
   recorded as *unresolved* or *unverified* — not assumed permissive.

---

## 2. What is in the file, and who authored it

| Component | Where it appears | Origin |
| --- | --- | --- |
| Taxonomy design: node IDs, hierarchy, `granularity_level`, `resolution_eligibility`, facets, grouping kinds | `classification_nodes[]`, `secondary_groupings[]` | WildDex original work |
| Mapping decisions: exclusions, exclusion categories/reasons, composite splits, polysemy disambiguation, remediation notes | `source_mappings[]` | WildDex original work (informed by upstream sources) |
| Resolution configuration (thresholds, normalisation, outlier ratio) | `datasets[].resolution_config` | WildDex original work |
| Record structure, `metadata`, ID conventions, JSON Schema | whole file / `*.schema.json` | WildDex original work |
| ImageNet class labels, class indices, index→synset mapping, `wn30` URIs | `source_mappings[]` (`imagenet-1k`) | Third-party (sources A, A2, D) |
| ML Kit label strings and indices | `source_mappings[]` (`mlkit-image-labeling`) | Third-party (source B) |
| WordNet synset identifiers, lemmas, glosses | node `synonyms` / `definition`, `external_ids`, `polysemy_disclosure`, grouping/attribute records | Third-party (source C) |

---

## 3. Component licensing status

### A. ImageNet-1K-derived class metadata — **UNRESOLVED**

- **Upstream:** ImageNet / ILSVRC 2012 — <https://www.image-net.org/>,
  terms: <https://www.image-net.org/download>, access agreement:
  <https://image-net.org/accessagreement>.
- **What this repository contains:** class *labels*, *indices*, *synset identifiers* and
  *URIs* only. **No ImageNet photographs are included.**
- **What ImageNet's terms say (as mirrored by third parties):** the ImageNet access agreement
  permits use of the database *"only for non-commercial research and educational purposes"*,
  binds a for-profit employer, and is revocable by Princeton University and Stanford
  University. See [`SOURCES.md`](SOURCES.md#a-imagenet-1k-ilsvrc-2012) for why this could not
  be re-read at the source on 2026-12-07.
- **Status:** it is **not established** that redistributing ImageNet-derived *class metadata*
  (labels + index + synset mapping) is permitted, either commercially or unmodified. Two
  distinct questions remain open:
  1. whether the class-label/identifier strings are governed by ImageNet's access agreement
     at all, given that the underlying synset identifiers are WordNet's; and
  2. whether any such grant extends to redistribution and commercial use.
- **Claims explicitly *not* made:** that ImageNet is public domain; that ImageNet metadata is
  unrestricted; that this dataset may be used commercially on the strength of ImageNet alone.
- **Action required:** obtain a written clarification from the ImageNet team, or replace the
  ImageNet-derived portion with an equivalently sourced class list whose terms are clear,
  before making any commercial-use claim.

### A2. Waikato WekaDeeplearning4j class map — **not separately stated**

- **Upstream:** <https://deeplearning.cms.waikato.ac.nz/user-guide/class-maps/IMAGENET/> from
  the project <https://github.com/Waikato/wekaDeeplearning4j>.
- **Role:** retrieval/reference source for alternate label text; **not** the owner of ImageNet.
- **Status:** the repository carries a **GPL-3.0** licence (GitHub API, verified 2026-12-07);
  the documentation page does not state a licence for the class-map table itself. Whether GPL
  reaches documentation/data tables, and whether label strings copied from it are derivative
  works, has **not** been established here.
- **Claims not made:** that this page is the source of ImageNet's own licensing; that the
  table is public domain.

### B. ML Kit Image Labeling label map — **CC BY 4.0, attribution required**

- **Upstream:** <https://developers.google.com/ml-kit/vision/image-labeling/label-map>
  (label-map documentation page, last updated 2024-07-10).
- **What this repository contains:** the **430 label strings and their indices** only.
- **What is *not* included:** the ML Kit model, its files, its architecture, or its **weights**.
  Nothing in this dataset was produced by running the model, and no model artefact is
  redistributed. Google's terms governing the ML Kit SDK and model are therefore not engaged
  by this repository.
- **Page licence (verbatim from the page footer):** *"Except as otherwise noted, the content
  of this page is licensed under the Creative Commons Attribution 4.0 License, and code
  samples are licensed under the Apache 2.0 License."*
- **Status:** usable under **CC BY 4.0** with attribution. Note that CC BY 4.0 permits
  commercial use *of the licensed material* — this does **not** extend to the other components
  of this dataset, which remain governed by their own rows in this table.
- **Attribution:** see §5.
- **Also:** Google and ML Kit are trademarks of Google LLC. This dataset is not affiliated
  with or endorsed by Google.

### C. WordNet — **licence verified; full notice reproduced below**

- **Upstream:** Princeton WordNet 3.0, distributed via Open Multilingual WordNet English 2.0
  (<https://github.com/omwn/omw-data>). Licence page:
  <https://wordnet.princeton.edu/license-and-commercial-use>.
- **What this repository contains:** synset **identifiers**, **lemma** lists and **gloss**
  text used in the taxonomy, mappings and polysemy disclosures. **The WordNet database files
  are not redistributed.**
- **Status:** the WordNet licence *permits* use, copying, modification and distribution —
  **conditioned on** the copyright notice and disclaimer appearing on all copies, including
  modifications. That condition is satisfied by reproducing the notice in full below, and it
  must be carried forward by anyone who redistributes this dataset or derivative copies of
  the WordNet-derived fields.
- **Version note:** the dataset declares `omw-en:2.0 (Princeton WordNet 3.0)`; the OMW
  *package* version and the WordNet *release* are different things and are both recorded.
  See [`SOURCES.md`](SOURCES.md#c-wordnet-princeton-wordnet-30-via-open-multilingual-wordnet-english-20).

#### Required WordNet copyright notice and disclaimer (reproduce with any copy of this dataset)

```text
WordNet 3.0
Copyright 2006 by Princeton University. All rights reserved.

Permission to use, copy, modify and distribute this software and database and its
documentation for any purpose and without fee or royalty is hereby granted, provided
that you agree to comply with the following copyright notice and statements,
including the disclaimer, and that the same appear on ALL copies of the software,
database and documentation, including modifications that you make for internal use
or for distribution.

THIS SOFTWARE AND DATABASE IS PROVIDED "AS IS" AND PRINCETON UNIVERSITY MAKES NO
REPRESENTATIONS OR WARRANTIES, EXPRESS OR IMPLIED. BY WAY OF EXAMPLE, BUT NOT
LIMITATION, PRINCETON UNIVERSITY MAKES NO REPRESENTATIONS OR WARRANTIES OF
MERCHANTABILITY OR FITNESS FOR ANY PARTICULAR PURPOSE OR THAT THE USE OF THE
LICENSED SOFTWARE, DATABASE OR DOCUMENTATION WILL NOT INFRINGE ANY THIRD PARTY
PATENTS, COPYRIGHTS, TRADEMARKS OR OTHER RIGHTS.

The name of Princeton University or Princeton may not be used in advertising or
publicity pertaining to distribution of the software and/or database.

Title to copyright in this software, database and any associated documentation
shall at all times remain with Princeton University and LICENSEE agrees to
preserve same.
```

*(Text as published for WordNet Release 3.0 at
<https://wordnet.princeton.edu/license-and-commercial-use>, retrieved 2026-12-07; the site
renders "MERCHANTABILITY" across a line break.)*

**Attribution:** WordNet is developed by the Princeton WordNet Project; the OMW English data
is maintained by the Open Multilingual WordNet project.

### D. Francis Nielsen's ImageNet → WordNet mapping (Gist) — **UNVERIFIED**

- **Upstream:** <https://gist.github.com/fnielsen/4a5c94eaa6dcdf29b7a62d886f540372>
- **Role:** development reference / retrieval source for the index→synset mapping used on all
  1,000 ImageNet records.
- **Status:** the Gist carries **no LICENSE file and no licence statement** (checked
  2026-12-07). Public accessibility is not a licence; absent an explicit grant, all rights
  remain with the author. Its licensing status is therefore recorded as **unverified**.
- **Claims not made:** that the Gist is openly licensed; that it belongs to Princeton
  University (the `wordnet-rdf.princeton.edu` URIs inside the file identify the *synsets*, not
  the authorship of the mapping table).
- **Action required:** obtain an explicit licence from the author, or regenerate the mapping
  from a source with clear terms, before relying on this component for redistribution.

### WildDex original curation — **no licence assigned yet**

- **What:** the taxonomy design and IDs, mapping decisions, exclusion ledger, resolution
  configuration, record structure and schema (see §2).
- **Status:** the dataset author has **not yet selected a licence** for the original WildDex
  portions. Until one is published, **all rights are reserved** for those portions — this
  release is distributable for inspection and evaluation, but it is not an open-licensed
  dataset.
- **Why it is not simply "MIT/CC0 everything":** assigning a permissive licence to the file
  as a whole would misrepresent the third-party components above (two of which are
  unresolved) and would conflict with the WordNet notice condition and the ML Kit attribution
  requirement.
- **Action required (owner decision before public release):** choose a licence for the
  original curation — e.g. CC BY 4.0 (attribution), CC BY-SA 4.0 (attribution + share-alike),
  or a "data licence + separate code licence" split — and state it in this file and in a
  root `LICENSE`. A permissive data licence can be applied to the *original* portions once
  the unresolved components are resolved or excised.

---

## 4. Summary of what may and may not be claimed today

| Claim | Status |
| --- | --- |
| The dataset validates against its published schema and its internal references resolve | ✅ verified |
| WordNet-derived content may be redistributed with the notice above | ✅ verified |
| ML Kit label strings may be redistributed with CC BY 4.0 attribution | ✅ verified |
| The original WildDex curation is authored by WildDex | ✅ verifiable from this repository |
| The dataset as a whole is CC0 / public domain | ❌ **not claimed, not true** |
| The dataset as a whole is free of third-party restrictions | ❌ **not claimed** |
| The dataset is safe for commercial use end-to-end | ❌ **not claimed** — open items in §6 |
| The Francis Nielsen Gist content is openly licensed | ❌ **not established** |
| ImageNet-derived class metadata may be redistributed freely | ❌ **not established** |

---

## 5. Attribution requirements when you redistribute

If you publish a copy or a derivative of this dataset, carry forward at least:

1. **WordNet** — the full copyright notice and disclaimer in §3C (required by the licence).
2. **ML Kit label map** — attribution to Google's *ML Kit image labeling: Labels for default
   model* documentation (<https://developers.google.com/ml-kit/vision/image-labeling/label-map>),
   licensed CC BY 4.0.
3. **This repository** — a reference to the WildDex Classification Index and its version tag.
4. **Upstream ImageNet and Gist sources** — cite them as sources even though their own
   licensing is unresolved; do not present their content as original WildDex work.

Suggested short credit line:

> WildDex Classification Index vX.Y.Z — animal classification index derived from ImageNet-1K
> class metadata (image-net.org), the ML Kit image-labeling label map (Google, CC BY 4.0),
> and Princeton WordNet 3.0 via Open Multilingual WordNet English 2.0 (WordNet licence,
> copyright 2006 Princeton University). ImageNet-derived and Gist-derived components remain
> subject to unresolved upstream terms; see DATA_LICENSES.md.

---

## 6. Open items to close before a public, versioned release

1. **ImageNet-derived class metadata** — obtain clarification on redistribution of
   label/identifier metadata (§3A).
2. **Francis Nielsen Gist** — obtain an explicit licence, or regenerate the index→synset
   mapping from a source with clear terms (§3D).
3. **WekaDeeplearning4j class-map table** — confirm whether the page content is GPL-3.0 and
   whether that reaches the 397 alternate labels retained here (§3A2).
4. **Licence for the original WildDex curation** — owner decision required (§3 WildDex).
5. **Re-verify ImageNet's terms at the source** — image-net.org was unreachable from the
   publication environment on 2026-12-07 (§3A / `SOURCES.md`).

Until items 1–4 are closed, this repository should be published as a **research/inspection
release**, not as an open-data or commercially-licensed release.

---

## 7. Disclaimer

The dataset is provided as-is, without warranty of any kind. The upstream components carry
their own disclaimers — notably the WordNet notice above and the ImageNet access agreement's
disclaimer of warranties. Nothing in this file is legal advice; item 1–5 above should be
reviewed by counsel before commercial distribution.
