package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ModelPredictionInput
import com.example.data.classification.MultiLabelSemanticResolver
import com.example.data.classification.SoftMaxTaxonomyResolver
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.models.AiEngineSource
import com.example.data.models.OfflineConfidencePolicy
import com.example.data.models.OfflineConfidenceTier
import com.example.data.models.SpeciesEntry
import com.example.data.models.resolveOfflineConfidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineConfidencePolicyTest {

    @Test
    fun `threshold boundaries evaluate 50 and 75 percent accurately`() {
        val below50 = OfflineConfidencePolicy.evaluate(0.49f)
        assertEquals(OfflineConfidenceTier.LOW, below50.tier)
        assertEquals("49%", below50.formattedPercent)

        val justBelow50 = OfflineConfidencePolicy.evaluate(0.499f)
        assertEquals(OfflineConfidenceTier.LOW, justBelow50.tier)
        assertEquals("49.9%", justBelow50.formattedPercent)

        val exact50 = OfflineConfidencePolicy.evaluate(0.50f)
        assertEquals(OfflineConfidenceTier.ACCEPTED, exact50.tier)
        assertEquals("50%", exact50.formattedPercent)

        val midAccepted = OfflineConfidencePolicy.evaluate(0.64f)
        assertEquals(OfflineConfidenceTier.ACCEPTED, midAccepted.tier)
        assertEquals("64%", midAccepted.formattedPercent)

        val exact75 = OfflineConfidencePolicy.evaluate(0.75f)
        assertEquals(OfflineConfidenceTier.ACCEPTED, exact75.tier)
        assertEquals("75%", exact75.formattedPercent)

        val justAbove75 = OfflineConfidencePolicy.evaluate(0.751f)
        assertEquals(OfflineConfidenceTier.HIGH, justAbove75.tier)
        assertEquals("75.1%", justAbove75.formattedPercent)

        val above75 = OfflineConfidencePolicy.evaluate(0.76f)
        assertEquals(OfflineConfidenceTier.HIGH, above75.tier)
        assertEquals("76%", above75.formattedPercent)
    }

    @Test
    fun `resolvers reject below 50 percent single prediction and accept 50 percent and above`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val index = ClassificationIndex.fromAssets(context)
        val softMaxResolver = SoftMaxTaxonomyResolver(index)
        val observerResolver = MultiLabelSemanticResolver(index)

        // Scout/Ranger SoftMax: imagenet-1k:277 ("red fox")
        val rejected = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.49f))
        )
        assertTrue(rejected is TaxonomicResolutionResult.LowConfidence)
        assertEquals(0.49f, (rejected as TaxonomicResolutionResult.LowConfidence).bestScore!!, 0.0001f)

        val acceptedAt50 = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 277, rawLabel = "red fox", score = 0.50f))
        )
        assertTrue(acceptedAt50 is TaxonomicResolutionResult.Accepted)
        assertEquals(0.50f, (acceptedAt50 as TaxonomicResolutionResult.Accepted).confidence, 0.0001f)

        // Observer MultiLabel: mlkit-image-labeling:360 ("Dog")
        val observerBelow50 = observerResolver.resolve(
            listOf(ModelPredictionInput(index = 360, rawLabel = "Dog", score = 0.499f))
        )
        assertTrue(observerBelow50 is TaxonomicResolutionResult.LowConfidence)
        assertEquals(0.499f, (observerBelow50 as TaxonomicResolutionResult.LowConfidence).bestScore!!, 0.0001f)

        val observerAt50 = observerResolver.resolve(
            listOf(ModelPredictionInput(index = 360, rawLabel = "Dog", score = 0.50f))
        )
        assertTrue(observerAt50 is TaxonomicResolutionResult.Accepted)
        assertEquals(0.50f, (observerAt50 as TaxonomicResolutionResult.Accepted).confidence, 0.0001f)
    }

    @Test
    fun `resolveOfflineConfidence applies exclusively to offline source and supports legacy descriptions`() {
        val offlineNew = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMMA_LOCAL.storageKey,
            confidenceScore = 0.75
        )
        val offlineNewEval = offlineNew.resolveOfflineConfidence()!!
        assertEquals(OfflineConfidenceTier.ACCEPTED, offlineNewEval.tier)
        assertEquals("75%", offlineNewEval.formattedPercent)

        val offlineLegacyWithClue = SpeciesEntry(
            commonName = "Squirrel",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMMA_LOCAL.storageKey,
            confidenceScore = null,
            shortDescription = "Squirrel spotted in the wild and logged by WildDex's instant offline classifier. Field cues matched Squirrel (38%)."
        )
        val legacyEval = offlineLegacyWithClue.resolveOfflineConfidence()!!
        assertEquals(OfflineConfidenceTier.LOW, legacyEval.tier)
        assertEquals("38%", legacyEval.formattedPercent)

        val offlineLegacyExact = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMMA_LOCAL.storageKey,
            confidenceScore = null,
            shortDescription = "A quick woodland runner."
        )
        assertNull(offlineLegacyExact.resolveOfflineConfidence())

        val observerEntry = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.OBSERVER.storageKey,
            confidenceScore = 0.84
        )
        assertEquals(OfflineConfidenceTier.HIGH, observerEntry.resolveOfflineConfidence()?.tier)

        val scoutEntry = SpeciesEntry(
            commonName = "Kit Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.SCOUT.storageKey,
            confidenceScore = 0.64
        )
        assertEquals(OfflineConfidenceTier.ACCEPTED, scoutEntry.resolveOfflineConfidence()?.tier)

        val rangerEntry = SpeciesEntry(
            commonName = "Snow Leopard",
            sourceType = "scanned",
            aiSource = AiEngineSource.RANGER.storageKey,
            confidenceScore = 0.92
        )
        assertEquals(OfflineConfidenceTier.HIGH, rangerEntry.resolveOfflineConfidence()?.tier)

        val onlineCloud = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMINI_CLOUD.storageKey,
            confidenceScore = 0.40
        )
        assertNull(onlineCloud.resolveOfflineConfidence())

        val onlineNano = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMINI_NANO.storageKey,
            confidenceScore = 0.40
        )
        assertNull(onlineNano.resolveOfflineConfidence())

        val starter = SpeciesEntry(
            commonName = "Red Fox",
            sourceType = "sample",
            aiSource = AiEngineSource.SAMPLE.storageKey,
            confidenceScore = 0.40
        )
        assertNull(starter.resolveOfflineConfidence())
    }

    @Test
    fun `toCreateMap includes confidenceScore only when non-null and preserves vision pack aiSource`() {
        val withConfidence = SpeciesEntry(
            speciesKey = "red_fox",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            habitat = "Forest",
            diet = "Omnivore",
            shortDescription = "A fox.",
            sourceType = "scanned",
            aiSource = AiEngineSource.RANGER.storageKey,
            confidenceScore = 0.82
        ).toCreateMap("uid_1")
        assertEquals(0.82, withConfidence["confidenceScore"] as Double, 0.0001)
        assertEquals("RANGER", withConfidence["aiSource"])

        val withoutConfidence = SpeciesEntry(
            speciesKey = "red_fox",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            habitat = "Forest",
            diet = "Omnivore",
            shortDescription = "A fox.",
            sourceType = "scanned",
            aiSource = AiEngineSource.GEMINI_CLOUD.storageKey,
            confidenceScore = null
        ).toCreateMap("uid_1")
        assertFalse(withoutConfidence.containsKey("confidenceScore"))
        assertEquals("GEMINI_CLOUD", withoutConfidence["aiSource"])
    }
}
