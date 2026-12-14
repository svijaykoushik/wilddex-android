package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.data.models.Ability
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.components.ElasticOverscrollOffsetKey
import com.example.ui.screens.CreatureDetailsBody
import com.example.ui.screens.DetailsPagerScreen
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class CreatureCardTabNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleSpecies(id: String, name: String, key: String): SpeciesEntry =
        SpeciesEntry(
            id = id,
            userId = "trainer_1",
            speciesKey = key,
            commonName = name,
            scientificName = "Animalia $key",
            rarity = Rarity.RARE.name,
            habitat = "Forest",
            diet = "Omnivore",
            shortDescription = "Sample description for $name.",
            abilities = listOf(Ability("Agility", 0.8f)),
            moves = listOf(Move("Dash", "Speed")),
            lore = Lore("Sci $name", "Folk $name", "Poem $name")
        )

    private fun visibleNodeWithTag(tag: String, viewportWidthPx: Float): SemanticsNodeInteraction {
        val nodes = composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        val index = nodes.indexOfFirst { node ->
            val bounds = node.boundsInRoot
            bounds.width > 0f && bounds.center.x >= 0f && bounds.center.x <= viewportWidthPx
        }
        require(index >= 0) {
            "No onscreen node for tag '$tag' in 0..$viewportWidthPx; found=${nodes.map { it.boundsInRoot }}"
        }
        return composeTestRule.onAllNodesWithTag(tag)[index]
    }

    @Test
    fun `all four tabs render without label clipping and distribute width on 360dp screen`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")

        composeTestRule.setContent {
            AppTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    CreatureDetailsBody(
                        species = fox,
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
        }

        composeTestRule.waitForIdle()

        val tabBarBounds = composeTestRule.onNodeWithTag("details_tab_bar")
            .fetchSemanticsNode()
            .boundsInRoot

        val tabSpecs = listOf(
            "details_tab_overview" to "Overview",
            "details_tab_strengths" to "Strengths",
            "details_tab_moves" to "Moves",
            "details_tab_field_notes" to "Field Notes"
        )

        var previousRight = tabBarBounds.left
        tabSpecs.forEach { (tag, label) ->
            val tabNode = composeTestRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .fetchSemanticsNode()
            val textNode = composeTestRule.onNodeWithText(label)
                .assertIsDisplayed()
                .fetchSemanticsNode()

            // Verify zero visual text overflow / clipping via Compose TextLayoutResult
            val layoutResults = mutableListOf<TextLayoutResult>()
            val getLayoutAction = textNode.config[SemanticsActions.GetTextLayoutResult].action
            assertTrue("Expected GetTextLayoutResult action on $label", getLayoutAction?.invoke(layoutResults) == true)
            val textLayout = layoutResults.first()
            val intrinsicTextWidth = textLayout.multiParagraph.maxIntrinsicWidth
            assertFalse(
                "Tab label '$label' must not exceed maxLines=1",
                textLayout.multiParagraph.didExceedMaxLines
            )
            assertEquals(1, textLayout.lineCount)
            assertTrue(
                "Tab label '$label' rendered width (${textLayout.size.width}) must fit intrinsic width ($intrinsicTextWidth)",
                textLayout.size.width + 1f >= intrinsicTextWidth
            )

            // Verify adequate horizontal padding around the text and non-overlapping layout
            val tabWidth = tabNode.boundsInRoot.width
            assertTrue(
                "Tab '$label' width ($tabWidth) should exceed text width ($intrinsicTextWidth) with horizontal padding",
                tabWidth >= intrinsicTextWidth + 12f
            )
            assertTrue(
                "Tab '$label' left (${tabNode.boundsInRoot.left}) should stay inside tab bar",
                tabNode.boundsInRoot.left >= previousRight - 1f
            )
            assertTrue(
                "Tab '$label' right (${tabNode.boundsInRoot.right}) should stay inside tab bar (${tabBarBounds.right})",
                tabNode.boundsInRoot.right <= tabBarBounds.right + 1f
            )
            previousRight = tabNode.boundsInRoot.right
        }
    }

    @Test
    fun `tap navigation updates selected tab, indicator alignment, and displayed content`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")

        composeTestRule.setContent {
            AppTheme {
                CreatureDetailsBody(
                    species = fox,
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
        composeTestRule.onNodeWithTag("details_tab_overview").assertIsSelected()
        composeTestRule.onNodeWithText("About This Creature").assertIsDisplayed()

        // Tap Strengths
        composeTestRule.onNodeWithTag("details_tab_strengths").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("details_tab_strengths").assertIsSelected()
        composeTestRule.onNodeWithTag("details_tab_overview").assertIsNotSelected()
        composeTestRule.onNodeWithText("Natural Strengths").assertIsDisplayed()

        val strengthsBounds = composeTestRule.onNodeWithTag("details_tab_strengths")
            .fetchSemanticsNode().boundsInRoot
        val indicatorBounds = composeTestRule.onNodeWithTag("details_tab_indicator")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Indicator (${indicatorBounds.center.x}) should align with Strengths tab (${strengthsBounds.left}..${strengthsBounds.right})",
            indicatorBounds.center.x in strengthsBounds.left..strengthsBounds.right
        )

        // Tap Moves
        composeTestRule.onNodeWithTag("details_tab_moves").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("details_tab_moves").assertIsSelected()
        composeTestRule.onNodeWithText("Signature Moves").assertIsDisplayed()

        // Tap Field Notes
        composeTestRule.onNodeWithTag("details_tab_field_notes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("details_tab_field_notes").assertIsSelected()
        composeTestRule.onNodeWithText("Listen Aloud").assertIsDisplayed()
    }

    @Test
    fun `tab swipe takes priority over creature navigation and hands off at first and last tab`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")
        val tiger = sampleSpecies("id_tiger", "Bengal Tiger", "bengal_tiger")
        val all = listOf(fox, raven, tiger)
        var viewportWidthPx = 360f

        composeTestRule.setContent {
            viewportWidthPx = with(LocalDensity.current) { 360.dp.toPx() }
            AppTheme {
                DetailsPagerScreen(
                    initialCreatureId = "id_raven",
                    creaturesState = UiState.Success(all),
                    filteredCreatures = all,
                    onResolveSpecies = { id -> all.firstOrNull { it.id == id } },
                    onBack = {},
                    onGoToScanner = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRenameCreature = { _, _ -> },
                    onReleaseCreature = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Scroll the active creature's tab pager into view
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performScrollTo()
        composeTestRule.waitForIdle()

        // 1. Overview -> swipe left -> Strengths (NOT next creature)
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()
        visibleNodeWithTag("details_tab_strengths", viewportWidthPx).assertIsSelected()

        // 2. Strengths -> swipe left -> Moves
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()
        visibleNodeWithTag("details_tab_moves", viewportWidthPx).assertIsSelected()

        // 3. Moves -> fast wide swipe left -> Field Notes (never overshoots to next creature)
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput {
            swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 80L)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()
        visibleNodeWithTag("details_tab_field_notes", viewportWidthPx).assertIsSelected()

        // 4. Field Notes -> swipe right -> Moves
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()
        visibleNodeWithTag("details_tab_moves", viewportWidthPx).assertIsSelected()

        // Return to Field Notes, then swipe left -> Next creature (Bengal Tiger, Card 3 of 3)
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        visibleNodeWithTag("details_tab_field_notes", viewportWidthPx).assertIsSelected()

        // 5. Field Notes -> swipe left -> Next creature
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 3 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Navigate back to Common Raven (Card 2) via hero area outside tab body
        visibleNodeWithTag("details_hero_image", viewportWidthPx).performScrollTo()
        composeTestRule.waitForIdle()
        visibleNodeWithTag("details_hero_image", viewportWidthPx).performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Return to Overview tab on Raven, then swipe right -> Previous creature (Red Fox, Card 1 of 3)
        visibleNodeWithTag("details_tab_overview", viewportWidthPx).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        visibleNodeWithTag("details_tab_overview", viewportWidthPx).assertIsSelected()

        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performScrollTo()
        composeTestRule.waitForIdle()

        // 6. Overview -> swipe right -> Previous creature
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 1 of 3 • Caught in My WildDex").assertIsDisplayed()
    }

    @Test
    fun `boundary swipes on outer creatures trigger elastic overscroll from tab edges and hero swipe stays active`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")
        val all = listOf(fox, raven)
        var viewportWidthPx = 360f

        composeTestRule.setContent {
            viewportWidthPx = with(LocalDensity.current) { 360.dp.toPx() }
            AppTheme {
                DetailsPagerScreen(
                    initialCreatureId = "id_fox",
                    creaturesState = UiState.Success(all),
                    filteredCreatures = all,
                    onResolveSpecies = { id -> all.firstOrNull { it.id == id } },
                    onBack = {},
                    onGoToScanner = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRenameCreature = { _, _ -> },
                    onReleaseCreature = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 1 of 2 • Caught in My WildDex").assertIsDisplayed()

        // Dragging right inside Overview tab on the first creature triggers elastic start overscroll
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performScrollTo()
        composeTestRule.waitForIdle()
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput {
            down(center)
            moveBy(Offset(260f, 0f))
        }
        composeTestRule.waitForIdle()
        val startStretch = composeTestRule.onNodeWithTag("details_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertTrue("Expected positive elastic overscroll on first creature from Overview tab, got $startStretch", startStretch > 0f)
        visibleNodeWithTag("creature_tab_pager", viewportWidthPx).performTouchInput { up() }
        composeTestRule.waitForIdle()

        // Switch to Strengths tab, then swipe left on hero image -> still moves directly to next creature
        visibleNodeWithTag("details_tab_strengths", viewportWidthPx).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        visibleNodeWithTag("details_tab_strengths", viewportWidthPx).assertIsSelected()

        visibleNodeWithTag("details_hero_image", viewportWidthPx).performScrollTo()
        composeTestRule.waitForIdle()
        visibleNodeWithTag("details_hero_image", viewportWidthPx).performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 2 • Caught in My WildDex").assertIsDisplayed()
    }
}
