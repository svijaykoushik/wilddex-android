package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.models.AiEngineSource
import com.example.data.models.IdentificationCandidate
import com.example.data.models.IdentificationDetails
import com.example.data.models.IdentificationMappingDetails
import com.example.data.models.Lore
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.screens.OverviewTab
import com.example.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IdentificationDetailsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun creatureWithProvenance(): SpeciesEntry = SpeciesEntry(
        id = "fox_with_details",
        speciesKey = "unprofiled_fox",
        commonName = "Rusty",
        scientificName = "Vulpes vulpes",
        rarity = Rarity.UNCOMMON.name,
        habitat = "Forests & Meadows",
        diet = "Omnivore",
        shortDescription = "A quick, clever woodland runner.",
        lore = Lore("Sci", "Folk", "Poem"),
        sourceType = "scanned",
        aiSource = AiEngineSource.SCOUT.storageKey,
        confidenceScore = 0.884,
        identificationDetails = IdentificationDetails(
            schemaVersion = 1,
            modelName = "Scout",
            modelKey = "SCOUT",
            topLabel = "red fox, Vulpes vulpes",
            topScore = 0.614,
            candidates = listOf(
                IdentificationCandidate("red fox, Vulpes vulpes", 0.614, IdentificationCandidate.ROLE_ROLLED_UP),
                IdentificationCandidate("kit fox, Vulpes macrotis", 0.270, IdentificationCandidate.ROLE_ROLLED_UP),
                IdentificationCandidate("abacus", 0.045, IdentificationCandidate.ROLE_EXCLUDED)
            ),
            mapping = IdentificationMappingDetails(
                originalClassification = "red fox, Vulpes vulpes + kit fox, Vulpes macrotis",
                indexEntryName = "Fox",
                resolvedCommonName = "Red Fox",
                resolvedScientificName = "Vulpes vulpes",
                mappingRelation = "Shared ancestor consensus",
                resolutionSummary = "Close top candidates agreed on the same branch.",
                taxonomicRank = "Genus",
                sourceIndexName = "ImageNet-1K",
                rolledUpCandidates = listOf("red fox, Vulpes vulpes", "kit fox, Vulpes macrotis"),
                ancestorRolledUpConfidence = 0.884
            )
        )
    )

    @Test
    fun `identification details are collapsed by default and expand to show raw scores and WildDex index mapping`() {
        composeTestRule.setContent {
            AppTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OverviewTab(species = creatureWithProvenance())
                }
            }
        }

        composeTestRule.waitForIdle()
        // Primary Overview info stays visible while technical content starts collapsed
        composeTestRule.onNodeWithText("About This Creature").assertIsDisplayed()
        composeTestRule.onNodeWithText("A quick, clever woodland runner.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("identification_details_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("identification_details_content").assertDoesNotExist()
        composeTestRule.onNodeWithText("WildDex index mapping").assertDoesNotExist()

        // Expand secondary section
        composeTestRule.onNodeWithTag("identification_details_toggle").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("identification_details_content").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Model identification").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Scout").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("61.4%").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("27%").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("4.5%").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithText("WildDex index mapping").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ImageNet-1K").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Fox (Genus)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Red Fox (Vulpes vulpes)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Shared ancestor consensus").performScrollTo().assertIsDisplayed()

        // Collapse again
        composeTestRule.onNodeWithTag("identification_details_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("identification_details_content").assertDoesNotExist()
    }

    @Test
    fun `historical record without identification details renders cleanly without disclosure row or errors`() {
        val legacyCreature = SpeciesEntry(
            id = "legacy_1",
            speciesKey = "barn_owl",
            commonName = "Barn Owl",
            scientificName = "Tyto alba",
            rarity = Rarity.RARE.name,
            habitat = "Barns & Meadows",
            diet = "Carnivore",
            shortDescription = "A silent night hunter.",
            lore = Lore("Sci", "Folk", "Poem"),
            sourceType = "scanned",
            aiSource = AiEngineSource.OBSERVER.storageKey,
            confidenceScore = 0.89,
            identificationDetails = null
        )

        composeTestRule.setContent {
            AppTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OverviewTab(species = legacyCreature)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("About This Creature").assertIsDisplayed()
        composeTestRule.onNodeWithText("A silent night hunter.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("identification_details_section").assertDoesNotExist()
    }
}
