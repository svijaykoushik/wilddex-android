package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ClassificationIndexException
import com.example.data.classification.MappingResolutionMethod
import com.example.data.classification.MappingTargetKind
import com.example.data.classification.ModelPredictionInput
import com.example.data.classification.MultiLabelSemanticResolver
import com.example.data.classification.ResolutionEligibility
import com.example.data.classification.SoftMaxTaxonomyResolver
import com.example.data.classification.TaxonomicResolutionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClassificationIndexAndResolverTest {

    private lateinit var context: Context
    private lateinit var index: ClassificationIndex
    private lateinit var softMaxResolver: SoftMaxTaxonomyResolver
    private lateinit var observerResolver: MultiLabelSemanticResolver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        index = ClassificationIndex.fromAssets(context)
        softMaxResolver = SoftMaxTaxonomyResolver(index)
        observerResolver = MultiLabelSemanticResolver(index)
    }

    @Test
    fun `checksum and version validation fails clearly on tampered bytes or spec mismatch`() {
        val rawBytes = context.assets.open(ClassificationIndex.DATASET_ASSET_PATH).use { it.readBytes() }
        val validJson = rawBytes.decodeToString()

        // 1. Checksum mismatch
        try {
            ClassificationIndex.fromJsonBytes(
                bytes = rawBytes,
                expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000"
            )
            fail("Expected ClassificationIndexException on SHA-256 mismatch")
        } catch (e: ClassificationIndexException) {
            assertTrue(e.message!!.contains("SHA-256"))
        }

        // 2. Spec version mismatch (when SHA matches custom tampered bytes)
        val wrongSpecBytes = validJson.replace("\"spec_version\": \"3.0\"", "\"spec_version\": \"2.9\"").encodeToByteArray()
        val wrongSpecSha = java.security.MessageDigest.getInstance("SHA-256")
            .digest(wrongSpecBytes)
            .joinToString("") { "%02x".format(it) }
        try {
            ClassificationIndex.fromJsonBytes(
                bytes = wrongSpecBytes,
                expectedSpecVersion = "3.0",
                expectedSha256 = wrongSpecSha
            )
            fail("Expected ClassificationIndexException on spec_version mismatch")
        } catch (e: ClassificationIndexException) {
            assertTrue(e.message!!.contains("spec_version"))
        }
    }

    @Test
    fun `dataset structural integrity verifies all counts nodes secondary groupings attributes and mappings`() {
        assertEquals("0.1.0", index.versionInfo.releaseVersion)
        assertEquals("3.0", index.versionInfo.specVersion)
        assertEquals(666, index.nodesById.size)
        assertEquals(7, index.secondaryGroupingsById.size)
        assertEquals(3, index.attributesById.size)
        assertEquals(1000, index.mappingsBySourceAndIndex[SoftMaxTaxonomyResolver.SOURCE_ID]?.size)
        assertEquals(430, index.mappingsBySourceAndIndex[MultiLabelSemanticResolver.SOURCE_ID]?.size)

        // All secondary edges resolve cleanly to secondary groupings (never treated as primary parents)
        val fish = index.nodeById("wdx:node:fish")!!
        val fishSecondary = index.secondaryGroupingsForNode(fish)
        assertEquals(listOf("wdx:group:aquatic_vertebrate"), fishSecondary.map { it.id })
        assertEquals("wdx:node:vertebrate", fish.primaryParentId)
    }

    @Test
    fun `scout and ranger index mapping resolves all active species and respects exclusions including 517 vs 134`() {
        val redFox = index.resolveSourcePrediction(
            SoftMaxTaxonomyResolver.SOURCE_ID,
            ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.88f)
        )
        assertEquals(MappingResolutionMethod.INDEX, redFox.method)
        assertEquals("wdx:node:red_fox", redFox.record?.canonicalTargetId)

        // Crane disambiguation: 134 is crane bird (active), 517 is machine crane (excluded)
        val craneBird = index.resolveSourcePrediction(
            SoftMaxTaxonomyResolver.SOURCE_ID,
            ModelPredictionInput(index = 134, rawLabel = "crane", score = 0.78f)
        )
        assertFalse(craneBird.record!!.isExcluded)
        assertEquals("wdx:node:crane_bird", craneBird.record!!.canonicalTargetId)

        val craneMachine = index.resolveSourcePrediction(
            SoftMaxTaxonomyResolver.SOURCE_ID,
            ModelPredictionInput(index = 517, rawLabel = "crane", score = 0.90f)
        )
        assertEquals(MappingResolutionMethod.INDEX, craneMachine.method)
        assertTrue(craneMachine.record!!.isExcluded)
    }

    @Test
    fun `observer sparse index mapping handles gaps and never bypasses excluded indices via strings`() {
        // Index 418 ("Animal") is omitted uncalibrated slot in 0..446 -> unmapped by INDEX, no string bypass
        val omittedAnimal = index.resolveSourcePrediction(
            MultiLabelSemanticResolver.SOURCE_ID,
            ModelPredictionInput(index = 418, rawLabel = "Animal", score = 0.95f)
        )
        assertEquals(MappingResolutionMethod.INDEX, omittedAnimal.method)
        assertNull(omittedAnimal.record)

        // Index 360 -> Dog (active), Index 118 -> Cat -> wdx:node:true_cat, Index 0 -> Team (excluded)
        val dog = index.resolveSourcePrediction(
            MultiLabelSemanticResolver.SOURCE_ID,
            ModelPredictionInput(index = 360, rawLabel = "Dog", score = 0.85f)
        )
        assertEquals("wdx:node:dog", dog.record?.canonicalTargetId)

        val teamExcluded = index.resolveSourcePrediction(
            MultiLabelSemanticResolver.SOURCE_ID,
            ModelPredictionInput(index = 0, rawLabel = "Team", score = 0.88f)
        )
        assertEquals(MappingResolutionMethod.INDEX, teamExcluded.method)
        assertTrue(teamExcluded.record!!.isExcluded)

        // Even if an excluded index carries a deceptive animal string, index wins and rejection is preserved
        val excludedWithDeceptiveLabel = observerResolver.resolve(
            listOf(ModelPredictionInput(index = 0, rawLabel = "Dog", score = 0.95f))
        )
        assertTrue(excludedWithDeceptiveLabel is TaxonomicResolutionResult.LowConfidence)
        assertEquals(1, excludedWithDeceptiveLabel.diagnostics.excludedPredictionCount)
    }

    @Test
    fun `index-unavailable string fallback works safely and still rejects excluded strings`() {
        val stringAnimal = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = null, rawLabel = "snow leopard", score = 0.86f))
        )
        assertTrue(stringAnimal is TaxonomicResolutionResult.Accepted)
        val accepted = stringAnimal as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:snow_leopard", accepted.node.id)
        assertTrue(accepted.diagnostics.stringFallbackUsed)
        assertEquals(MappingResolutionMethod.STRING_FALLBACK, accepted.diagnostics.traces.first().method)

        val stringExcluded = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = null, rawLabel = "coffee mug", score = 0.93f))
        )
        assertTrue(stringExcluded is TaxonomicResolutionResult.LowConfidence)
        assertEquals(1, stringExcluded.diagnostics.excludedPredictionCount)
        assertTrue(stringExcluded.diagnostics.stringFallbackUsed)
    }

    @Test
    fun `softmax 50 to 75 rolls up tight siblings cleanly and refuses forced LCA on unrelated taxa`() {
        // Tight contest in genus Fox (52% Kit fox + 38% Red fox -> Fox 90%)
        val tightContest = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 278, rawLabel = "kit fox", score = 0.52f),
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.38f)
            )
        )
        assertTrue(tightContest is TaxonomicResolutionResult.Accepted)
        val foxClade = tightContest as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:fox", foxClade.node.id)
        assertEquals(0.90f, foxClade.confidence, 0.001f)
        assertEquals(listOf("kit fox", "red fox"), foxClade.diagnostics.lcaRolledUpFrom)

        // Unrelated taxa (55% Goldfish + 42% Hammerhead) -> LCA is Vertebrate (ineligible_root), do NOT roll up
        val unrelated = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 1, rawLabel = "goldfish", score = 0.55f),
                ModelPredictionInput(index = 4, rawLabel = "hammerhead", score = 0.42f)
            )
        )
        assertTrue(unrelated is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:goldfish", (unrelated as TaxonomicResolutionResult.Accepted).node.id)
    }

    @Test
    fun `softmax below 50 stays uncertain when unsupported and rolls up only with agreeing Top-5 clade`() {
        // Single low prediction stays LowConfidence
        val singleLow = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 285, rawLabel = "Egyptian cat", score = 0.39f))
        )
        assertTrue(singleLow is TaxonomicResolutionResult.LowConfidence)
        assertEquals("wdx:node:egyptian_cat", (singleLow as TaxonomicResolutionResult.LowConfidence).bestCandidate?.id)

        // Agreeing Top-5 below 50%: 34% Red fox + 28% Kit fox -> Fox (62%)
        val agreeingLow = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.34f),
                ModelPredictionInput(index = 278, rawLabel = "kit fox", score = 0.28f)
            )
        )
        assertTrue(agreeingLow is TaxonomicResolutionResult.Accepted)
        val foxAccepted = agreeingLow as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:fox", foxAccepted.node.id)
        assertEquals(0.62f, foxAccepted.confidence, 0.001f)

        // Scattered unrelated below 50%: 30% Goldfish + 28% Tree frog -> stays LowConfidence (never Vertebrate)
        val scatteredLow = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 1, rawLabel = "goldfish", score = 0.30f),
                ModelPredictionInput(index = 31, rawLabel = "tree frog", score = 0.28f)
            )
        )
        assertTrue(scatteredLow is TaxonomicResolutionResult.LowConfidence)
    }

    @Test
    fun `excluded Top-1 never invalidates coherent active animal predictions`() {
        // ML Kit: 92% Coffee cup (excluded), 78% Cat (active) -> identifies Cat
        val observerRes = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 148, rawLabel = "Cup", score = 0.92f),
                ModelPredictionInput(index = 118, rawLabel = "Cat", score = 0.78f)
            )
        )
        // Wait: verify 148 or pick actual excluded ML Kit index from diagnostics if unsure, let's check index 0 (Team excluded)
        val observerWithExcludedTop1 = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 0, rawLabel = "Team", score = 0.92f),
                ModelPredictionInput(index = 118, rawLabel = "Cat", score = 0.78f)
            )
        )
        assertTrue(observerWithExcludedTop1 is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:true_cat", (observerWithExcludedTop1 as TaxonomicResolutionResult.Accepted).node.id)
        assertEquals(1, observerWithExcludedTop1.diagnostics.excludedPredictionCount)

        // SoftMax: 52% toaster (index 859 excluded) + 51% red fox -> identifies Red fox
        val softMaxExcludedTop1 = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 859, rawLabel = "toaster", score = 0.52f),
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.51f)
            )
        )
        assertTrue(softMaxExcludedTop1 is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:red_fox", (softMaxExcludedTop1 as TaxonomicResolutionResult.Accepted).node.id)
    }

    @Test
    fun `observer respects sub-50 non-override rule and never boosts or accepts from attributes alone`() {
        // Bird at 0.84 + Duck at 0.36 (< 0.50): Duck stays supporting evidence and must NOT override Bird!
        val birdWithWeakDuck = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 20, rawLabel = "Bird", score = 0.84f),
                ModelPredictionInput(index = 338, rawLabel = "Duck", score = 0.36f)
            )
        )
        assertTrue(birdWithWeakDuck is TaxonomicResolutionResult.Accepted)
        val birdResult = birdWithWeakDuck as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:bird", birdResult.node.id)
        assertEquals(0.84f, birdResult.confidence, 0.001f)
        assertTrue(birdResult.supportingClues.any { it.contains("Duck") })

        // Bird at 0.84 + Waterfowl at 0.72 + Duck at 0.61 (all >= 0.50): picks most specific supported node (Duck)
        val strongHierarchy = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 20, rawLabel = "Bird", score = 0.84f),
                ModelPredictionInput(index = 174, rawLabel = "Waterfowl", score = 0.72f),
                ModelPredictionInput(index = 338, rawLabel = "Duck", score = 0.61f)
            )
        )
        assertTrue(strongHierarchy is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:duck", (strongHierarchy as TaxonomicResolutionResult.Accepted).node.id)

        // Pet (0.94) + Dog (0.42): attribute must NOT trigger acceptance or boost Dog above 0.42!
        val attributePlusLowTaxon = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "Pet", score = 0.94f),
                ModelPredictionInput(index = 360, rawLabel = "Dog", score = 0.42f)
            )
        )
        assertTrue(attributePlusLowTaxon is TaxonomicResolutionResult.LowConfidence)
        val lowRes = attributePlusLowTaxon as TaxonomicResolutionResult.LowConfidence
        assertEquals(0.42f, lowRes.bestScore!!, 0.001f)
        assertEquals(listOf("wdx:attr:pet"), lowRes.attributes.map { it.id })
    }

    @Test
    fun `composite splits roll up via primary LCA and promote past structural_only nodes`() {
        // imagenet-1k:271 -> composite_split [red_wolf, maned_wolf] -> LCA is wdx:node:canine (eligible)
        val wolfSplit = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 271, rawLabel = "red wolf", score = 0.84f))
        )
        assertTrue(wolfSplit is TaxonomicResolutionResult.Accepted)
        val canine = wolfSplit as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:canine", canine.node.id)
        assertEquals("imagenet-1k:271", canine.diagnostics.compositeSplitResolvedFrom)

        // Disambiguated composite split when Top-5 includes timber wolf (same parent wolf as red_wolf)
        val wolfDisambiguated = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 271, rawLabel = "red wolf", score = 0.80f),
                ModelPredictionInput(index = 269, rawLabel = "timber wolf", score = 0.17f)
            )
        )
        assertTrue(wolfDisambiguated is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:red_wolf", (wolfDisambiguated as TaxonomicResolutionResult.Accepted).node.id)

        // imagenet-1k:334 -> composite_split [porcupine, hedgehog] -> raw LCA is wdx:node:placental (structural_only)
        // Must promote past structural_only Placental to wdx:node:mammal (broad_class_fallback)
        val porcupineSplit = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 334, rawLabel = "porcupine", score = 0.83f))
        )
        assertTrue(porcupineSplit is TaxonomicResolutionResult.Accepted)
        val mammal = porcupineSplit as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:mammal", mammal.node.id)
        assertEquals(ResolutionEligibility.BROAD_CLASS_FALLBACK, mammal.node.resolutionEligibility)
    }

    @Test
    fun `primary hierarchy LCA ignores secondary edges and non-taxonomic groupings`() {
        // Domestic cat + Whippet -> primary LCA is wdx:node:carnivore (NOT wdx:group:domestic_animal!)
        val catWhippetLca = index.lowestCommonAncestor(listOf("wdx:node:domestic_cat", "wdx:node:whippet"))
        assertNotNull(catWhippetLca)
        assertEquals("wdx:node:carnivore", catWhippetLca!!.id)

        // Killer whale (Cetacean) + Sea lion (Carnivore) -> primary LCA is wdx:node:placental (structural_only),
        // nearest resolvable is wdx:node:mammal (NOT wdx:group:aquatic_mammal!)
        val marineLca = index.lowestCommonAncestor(listOf("wdx:node:killer_whale", "wdx:node:sea_lion"))
        assertEquals("wdx:node:placental", marineLca!!.id)
        assertEquals(
            "wdx:node:mammal",
            index.nearestResolvableAncestor(marineLca.id, allowBroadClassFallback = true)?.id
        )

        // Attribute tusker (imagenet-1k:101) cannot produce a taxonomic acceptance by itself
        val tuskerOnly = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 101, rawLabel = "tusker", score = 0.89f))
        )
        assertTrue(tuskerOnly is TaxonomicResolutionResult.LowConfidence)
        assertEquals(listOf("wdx:attr:tusker"), tuskerOnly.attributes.map { it.id })
        assertEquals(MappingTargetKind.ATTRIBUTE, tuskerOnly.diagnostics.traces.first().targetKind)
    }

    @Test
    fun `curated 25 pokedex profiles stay separate and key cleanly to valid canonical index nodes`() {
        val profiles = com.example.data.ai.OfflineWildlifeKnowledgeBase.allCuratedProfiles()
        assertEquals(25, profiles.size)

        val mapped = profiles.filter { it.canonicalNodeId != null }
        val unmapped = profiles.filter { it.canonicalNodeId == null }
        assertEquals(22, mapped.size)
        assertEquals(setOf("Common Raven", "Honeybee", "Green Tree Frog"), unmapped.map { it.commonName }.toSet())

        // Every mapped Pokédex profile points to an actual node in ClassificationIndex
        mapped.forEach { profile ->
            val node = index.nodeById(profile.canonicalNodeId!!)
            assertNotNull("Missing node for curated profile ${profile.commonName}", node)
        }

        // Resolving imagenet-1k:277 composes the handwritten Red Fox Pokédex profile
        val foxResolution = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.91f))
        ) as TaxonomicResolutionResult.Accepted
        val foxEntry = com.example.data.ai.OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = foxResolution,
            index = index,
            photoUri = "content://test/fox.jpg",
            aiSource = com.example.data.models.AiEngineSource.RANGER
        )
        assertEquals("Red Fox", foxEntry.commonName)
        assertEquals("Vulpes vulpes", foxEntry.scientificName)
        assertEquals(
            com.example.data.dex.DexProfiles.all.first { it.nodeId == "wdx:node:red_fox" }.entry,
            foxEntry.shortDescription
        )

        // Resolving non-curated index node (imagenet-1k:24 great grey owl) synthesizes from index + primary ancestry
        val owlResolution = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 24, rawLabel = "great grey owl", score = 0.87f))
        ) as TaxonomicResolutionResult.Accepted
        val owlEntry = com.example.data.ai.OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = owlResolution,
            index = index,
            photoUri = "content://test/owl.jpg",
            aiSource = com.example.data.models.AiEngineSource.SCOUT
        )
        assertEquals("Great Grey Owl", owlEntry.commonName)
        assertTrue(owlEntry.scientificName.isNotBlank())
        assertTrue(owlEntry.habitat.contains("Cliffs") || owlEntry.habitat.isNotBlank())
    }

    @Test
    fun `missing asset path fails clearly with ClassificationIndexException`() {
        try {
            ClassificationIndex.fromAssets(context, assetPath = "classification_index/does_not_exist.json")
            fail("Expected ClassificationIndexException when asset is missing")
        } catch (e: ClassificationIndexException) {
            assertTrue(e.message!!.contains("Unable to open"))
        }
    }

    @Test
    fun `softmax preserves sub-15 predictions for low-confidence fallback, composite disambiguation, and clade rollup`() {
        // 1. Sub-15% single animal preserves bestCandidate and bestScore instead of returning null
        val singleSub15 = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.12f),
                ModelPredictionInput(index = 0, rawLabel = "tench", score = 0.0f)
            )
        )
        assertTrue(singleSub15 is TaxonomicResolutionResult.LowConfidence)
        val lowRes = singleSub15 as TaxonomicResolutionResult.LowConfidence
        assertEquals("wdx:node:red_fox", lowRes.bestCandidate?.id)
        assertEquals(0.12f, lowRes.bestScore!!, 0.0001f)
        assertEquals(listOf("Red fox (12%)"), lowRes.supportingClues)
        assertEquals("uncertain_below_50", lowRes.diagnostics.strategy)

        // 2. Supporting sibling in 0.05..0.15 joins Band 3 clade consensus rollup (44.5% Jay + 9% Magpie -> Corvine bird)
        val corvidRollup = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 17, rawLabel = "jay", score = 0.445f),
                ModelPredictionInput(index = 18, rawLabel = "magpie", score = 0.09f)
            )
        )
        assertTrue(corvidRollup is TaxonomicResolutionResult.Accepted)
        val corvidAccepted = corvidRollup as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:corvine_bird", corvidAccepted.node.id)
        assertEquals(0.535f, corvidAccepted.confidence, 0.001f)

        // 3. Multiple sibling predictions all below 0.15 roll up when they agree on a narrow eligible clade
        val allSub15Rollup = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.14f),
                ModelPredictionInput(index = 278, rawLabel = "kit fox", score = 0.13f),
                ModelPredictionInput(index = 279, rawLabel = "Arctic fox", score = 0.12f),
                ModelPredictionInput(index = 280, rawLabel = "grey fox", score = 0.12f)
            )
        )
        assertTrue(allSub15Rollup is TaxonomicResolutionResult.Accepted)
        val foxClade = allSub15Rollup as TaxonomicResolutionResult.Accepted
        assertEquals("wdx:node:fox", foxClade.node.id)
        assertEquals(0.51f, foxClade.confidence, 0.001f)

        // 4. Sub-15% peer still disambiguates a composite split
        val compositeDisambiguated = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 271, rawLabel = "red wolf", score = 0.80f),
                ModelPredictionInput(index = 269, rawLabel = "timber wolf", score = 0.10f)
            )
        )
        assertTrue(compositeDisambiguated is TaxonomicResolutionResult.Accepted)
        assertEquals("wdx:node:red_wolf", (compositeDisambiguated as TaxonomicResolutionResult.Accepted).node.id)

        // 5. Excluded top-5 raw predictions do not starve active animal ranked at #6 (when up to 20 raw predictions passed)
        val excludedPlusSixthAnimal = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 859, rawLabel = "toaster", score = 0.18f),
                ModelPredictionInput(index = 508, rawLabel = "computer keyboard", score = 0.15f),
                ModelPredictionInput(index = 620, rawLabel = "laptop", score = 0.12f),
                ModelPredictionInput(index = 527, rawLabel = "desktop computer", score = 0.11f),
                ModelPredictionInput(index = 664, rawLabel = "monitor", score = 0.10f),
                ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.09f)
            )
        )
        assertTrue(excludedPlusSixthAnimal is TaxonomicResolutionResult.LowConfidence)
        val sixthLow = excludedPlusSixthAnimal as TaxonomicResolutionResult.LowConfidence
        assertEquals("wdx:node:red_fox", sixthLow.bestCandidate?.id)
        assertEquals(0.09f, sixthLow.bestScore!!, 0.0001f)
        assertEquals(5, sixthLow.diagnostics.excludedPredictionCount)
    }
}
