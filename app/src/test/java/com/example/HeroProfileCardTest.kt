package com.example

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.screens.CreatureDetailsBody
import com.example.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HeroProfileCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun domesticDog(favorite: Boolean = false): SpeciesEntry = SpeciesEntry(
        id = "doc_dog",
        userId = "trainer_1",
        speciesKey = "domestic_dog",
        commonName = "Domestic Dog",
        scientificName = "Canis lupus familiaris",
        rarity = Rarity.COMMON.name,
        habitat = "Homes, Parks & Trails",
        diet = "Omnivore",
        shortDescription = "A loyal domesticated canine.",
        abilities = listOf(Ability("Loyalty", 0.9f)),
        moves = listOf(Move("Track Scent", "Focus")),
        lore = Lore("Sci", "Folk", "Poem"),
        favorite = favorite,
        sourceType = "scanned",
        aiSource = AiEngineSource.GEMMA_LOCAL.storageKey,
        confidenceScore = 0.91
    )

    @Test
    fun `hero profile card displays full width image, centered metadata, badges, and icon-only action buttons`() {
        var favoriteToggled = false
        var releaseRequested = false
        var renameRequested = false

        composeTestRule.setContent {
            AppTheme {
                CreatureDetailsBody(
                    species = domesticDog(favorite = false),
                    isSpeaking = false,
                    isActionInProgress = false,
                    onSpeak = {},
                    onStopSpeaking = {},
                    onCatchCreature = {},
                    onToggleFavorite = { favoriteToggled = true },
                    onRequestRename = { renameRequested = true },
                    onRequestRelease = { releaseRequested = true },
                    onDiscardDiscovery = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("details_hero_image").assertIsDisplayed()
        composeTestRule.onNodeWithText("Domestic Dog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Canis lupus familiaris").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Common").onFirst().assertIsDisplayed()
        composeTestRule.onNodeWithText("Offline Dex").assertIsDisplayed()

        // Action buttons are icon-only (no visible "Favorite" or "Release" text labels)
        composeTestRule.onNodeWithText("Favorite").assertDoesNotExist()
        composeTestRule.onNodeWithText("Release").assertDoesNotExist()

        composeTestRule.onNodeWithTag("details_favorite_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Favorite")
            .performClick()

        composeTestRule.onNodeWithTag("release_creature_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Release creature")
            .performClick()

        composeTestRule.onNodeWithTag("rename_creature_button")
            .assertIsDisplayed()
            .performClick()

        assertTrue(favoriteToggled)
        assertTrue(releaseRequested)
        assertTrue(renameRequested)
    }

    @Test
    fun `favorited hero card updates favorite button content description`() {
        composeTestRule.setContent {
            AppTheme {
                CreatureDetailsBody(
                    species = domesticDog(favorite = true),
                    isSpeaking = false,
                    isActionInProgress = false,
                    onSpeak = {},
                    onStopSpeaking = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRequestRename = {},
                    onRequestRelease = {},
                    onDiscardDiscovery = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Favorited").assertDoesNotExist()
        composeTestRule.onNodeWithTag("details_favorite_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Favorited")
    }

    @Test
    fun `hero profile card displays Observer, Scout, Ranger, and Gemini attribution badges`() {
        val sourceState = androidx.compose.runtime.mutableStateOf(AiEngineSource.OBSERVER)

        composeTestRule.setContent {
            AppTheme {
                CreatureDetailsBody(
                    species = domesticDog().copy(aiSource = sourceState.value.storageKey),
                    isSpeaking = false,
                    isActionInProgress = false,
                    onSpeak = {},
                    onStopSpeaking = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRequestRename = {},
                    onRequestRelease = {},
                    onDiscardDiscovery = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_engine_badge_observer").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Observer").onFirst().assertIsDisplayed()

        composeTestRule.runOnIdle { sourceState.value = AiEngineSource.SCOUT }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_engine_badge_scout").assertIsDisplayed()
        composeTestRule.onNodeWithText("Scout").assertIsDisplayed()

        composeTestRule.runOnIdle { sourceState.value = AiEngineSource.RANGER }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_engine_badge_ranger").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ranger").assertIsDisplayed()

        composeTestRule.runOnIdle { sourceState.value = AiEngineSource.GEMINI_CLOUD }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_engine_badge_gemini_cloud").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Gemini").onFirst().assertIsDisplayed()
    }
}
