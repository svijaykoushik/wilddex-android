package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.dex.DexProfiles
import com.example.data.models.AiEngineSource
import com.example.data.models.SpeciesEntry
import com.example.ui.screens.CreatureDetailsBody
import com.example.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h2000dp")
class DexProfileUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(key: String) {
        val species = SpeciesEntry(
            id = "id_$key",
            speciesKey = key,
            commonName = key,
            aiSource = AiEngineSource.SCOUT.storageKey,
            sourceType = "scanned",
            shortDescription = "stored text"
        )
        composeTestRule.setContent {
            AppTheme {
                CreatureDetailsBody(
                    species = species,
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
    }

    private fun profile(key: String) = DexProfiles.all.first { key in it.speciesKeys }

    @Test
    fun `a saved sighting shows the packaged profile on each tab`() {
        show("red_fox")
        val fox = profile("red_fox")

        composeTestRule.onNodeWithText(fox.epithet).assertIsDisplayed()
        composeTestRule.onNodeWithText(fox.entry).assertIsDisplayed()
        composeTestRule.onNodeWithText("stored text").assertDoesNotExist()

        composeTestRule.onNodeWithTag("details_tab_strengths").performClick()
        composeTestRule.onNodeWithText(fox.abilities.first().description).assertIsDisplayed()

        composeTestRule.onNodeWithTag("details_tab_moves").performClick()
        composeTestRule.onNodeWithText(fox.moves.first().description).assertIsDisplayed()

        composeTestRule.onNodeWithTag("details_tab_field_notes").performClick()
        composeTestRule.onNodeWithText(fox.lore).assertIsDisplayed()
        composeTestRule.onNodeWithText("Legend").assertDoesNotExist()
    }

    @Test
    fun `field notes tab is hidden when a profile has no lore`() {
        show("arctic_fox")

        composeTestRule.onNodeWithTag("details_tab_moves").assertIsDisplayed()
        composeTestRule.onNodeWithTag("details_tab_field_notes").assertDoesNotExist()
    }
}
