package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.example.data.models.Ability
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.components.ElasticOverscrollOffsetKey
import com.example.ui.screens.DetailsPagerScreen
import com.example.ui.screens.PrimaryTabsPager
import com.example.ui.screens.resolveCreatureDeckIds
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WildDexViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SwipeNavigationTest {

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

    @Test
    fun `resolveCreatureDeckIds prefers filtered list when target is present`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")
        val tiger = sampleSpecies("id_tiger", "Bengal Tiger", "bengal_tiger")

        val resolved = resolveCreatureDeckIds(
            initialCreatureId = "id_raven",
            filteredCreatures = listOf(fox, raven),
            creaturesState = UiState.Success(listOf(fox, raven, tiger))
        )

        assertEquals(listOf("id_fox", "id_raven"), resolved)
    }

    @Test
    fun `resolveCreatureDeckIds falls back to all creatures when filtered list excludes target`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")

        val resolved = resolveCreatureDeckIds(
            initialCreatureId = "id_raven",
            filteredCreatures = listOf(fox),
            creaturesState = UiState.Success(listOf(fox, raven))
        )

        assertEquals(listOf("id_fox", "id_raven"), resolved)
    }

    @Test
    fun `resolveCreatureDeckIds returns single entry for pending discovery`() {
        val resolved = resolveCreatureDeckIds(
            initialCreatureId = WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID,
            filteredCreatures = emptyList(),
            creaturesState = UiState.Success(emptyList())
        )

        assertEquals(listOf(WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID), resolved)
    }

    @Test
    fun `primary tabs pager navigates Scanner to WildDex to Guide and back with elastic boundaries`() {
        var latestPage = -1

        composeTestRule.setContent {
            AppTheme {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
                latestPage = pagerState.currentPage
                PrimaryTabsPager(
                    pagerState = pagerState,
                    scannerContent = {
                        Box(Modifier.fillMaxSize().testTag("tab_scanner_marker"), contentAlignment = Alignment.Center) {
                            Text("Scanner Tab")
                        }
                    },
                    wildDexContent = {
                        Box(Modifier.fillMaxSize().testTag("tab_wilddex_marker"), contentAlignment = Alignment.Center) {
                            Text("WildDex Tab")
                        }
                    },
                    guideContent = {
                        Box(Modifier.fillMaxSize().testTag("tab_guide_marker"), contentAlignment = Alignment.Center) {
                            Text("Guide Tab")
                        }
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(0, latestPage)
        composeTestRule.onNodeWithTag("tab_scanner_marker").assertIsDisplayed()

        // Dragging Left-to-Right on Scanner boundary triggers positive elastic stretch and returns to 0
        var stretchedOffsetStart = 0f
        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput {
            down(center)
            moveBy(Offset(260f, 0f))
        }
        composeTestRule.waitForIdle()
        stretchedOffsetStart = composeTestRule.onNodeWithTag("primary_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertTrue("Expected positive rubber-band offset on Scanner start boundary, got $stretchedOffsetStart", stretchedOffsetStart > 0f)

        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()
        val settledOffsetStart = composeTestRule.onNodeWithTag("primary_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertEquals(0f, settledOffsetStart, 0.5f)
        assertEquals(0, latestPage)

        // Swipe Right-to-Left: Scanner -> WildDex -> Guide
        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        assertEquals(1, latestPage)
        composeTestRule.onNodeWithTag("tab_wilddex_marker").assertIsDisplayed()

        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        assertEquals(2, latestPage)
        composeTestRule.onNodeWithTag("tab_guide_marker").assertIsDisplayed()

        // Dragging Right-to-Left on Guide boundary triggers negative elastic stretch and stays on Guide
        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput {
            down(center)
            moveBy(Offset(-260f, 0f))
        }
        composeTestRule.waitForIdle()
        val stretchedOffsetEnd = composeTestRule.onNodeWithTag("primary_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertTrue("Expected negative rubber-band offset on Guide end boundary, got $stretchedOffsetEnd", stretchedOffsetEnd < 0f)

        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput {
            up()
        }
        composeTestRule.waitForIdle()
        val settledOffsetEnd = composeTestRule.onNodeWithTag("primary_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertEquals(0f, settledOffsetEnd, 0.5f)
        assertEquals(2, latestPage)

        // Swipe Left-to-Right: Guide -> WildDex -> Scanner
        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        assertEquals(1, latestPage)

        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        assertEquals(0, latestPage)
    }

    @Test
    fun `details pager navigates across creature cards and triggers elastic overscroll at boundaries`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")
        val tiger = sampleSpecies("id_tiger", "Bengal Tiger", "bengal_tiger")
        val all = listOf(fox, raven, tiger)

        composeTestRule.setContent {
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

        // Swipe Right-to-Left -> Next Creature (Tiger, Card 3 of 3)
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 3 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Swipe Right-to-Left past last creature -> Elastic overscroll & remain on Tiger
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput {
            down(center)
            moveBy(Offset(-260f, 0f))
        }
        composeTestRule.waitForIdle()
        val endStretch = composeTestRule.onNodeWithTag("details_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertTrue("Expected negative rubber-band offset at last creature, got $endStretch", endStretch < 0f)
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { up() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 3 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Swipe Left-to-Right twice -> Raven -> Red Fox (Card 1 of 3)
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 3 • Caught in My WildDex").assertIsDisplayed()

        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 1 of 3 • Caught in My WildDex").assertIsDisplayed()

        // Swipe Left-to-Right past first creature -> Elastic overscroll & remain on Red Fox
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput {
            down(center)
            moveBy(Offset(260f, 0f))
        }
        composeTestRule.waitForIdle()
        val startStretch = composeTestRule.onNodeWithTag("details_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]
        assertTrue("Expected positive rubber-band offset at first creature, got $startStretch", startStretch > 0f)
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { up() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 1 of 3 • Caught in My WildDex").assertIsDisplayed()
    }

    @Test
    fun `details pager renders direct match immediately even when creaturesState has not yet emitted saved id`() {
        val fox = sampleSpecies("id_new_fox", "Red Fox", "red_fox")

        composeTestRule.setContent {
            AppTheme {
                DetailsPagerScreen(
                    initialCreatureId = "id_new_fox",
                    creaturesState = UiState.Success(emptyList()),
                    filteredCreatures = emptyList(),
                    onResolveSpecies = { id -> fox.takeIf { it.id == id } },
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
        composeTestRule.onAllNodesWithText("Red Fox").onFirst().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("This Creature Was Released or Moved").assertCountEquals(0)
    }

    @Test
    fun `details pager waits for direct DB fetch before showing missing creature card and renders fetched capture`() {
        val deferred = kotlinx.coroutines.CompletableDeferred<SpeciesEntry?>()
        var sawReleasedMessageDuringLoad = false

        composeTestRule.setContent {
            AppTheme {
                DetailsPagerScreen(
                    initialCreatureId = "id_async_fox",
                    creaturesState = UiState.Success(emptyList()),
                    filteredCreatures = emptyList(),
                    onResolveSpecies = { null },
                    onBack = {},
                    onGoToScanner = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRenameCreature = { _, _ -> },
                    onReleaseCreature = {},
                    onOpenSettings = {},
                    onEnsureCreatureLoaded = { deferred.await() }
                )
            }
        }

        composeTestRule.waitForIdle()
        if (composeTestRule.onAllNodesWithText("This Creature Was Released or Moved").fetchSemanticsNodes().isNotEmpty()) {
            sawReleasedMessageDuringLoad = true
        }
        composeTestRule.onNodeWithText("Loading...").assertIsDisplayed()

        deferred.complete(sampleSpecies("id_async_fox", "Arctic Fox", "arctic_fox"))
        composeTestRule.waitForIdle()

        assertTrue("MissingCreatureCard must never appear while resolving capture", !sawReleasedMessageDuringLoad)
        composeTestRule.onAllNodesWithText("Arctic Fox").onFirst().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("This Creature Was Released or Moved").assertCountEquals(0)
    }

    @Test
    fun `details pager shows released card only after ensure lookup confirms creature does not exist`() {
        composeTestRule.setContent {
            AppTheme {
                DetailsPagerScreen(
                    initialCreatureId = "missing_id",
                    creaturesState = UiState.Success(emptyList()),
                    filteredCreatures = emptyList(),
                    onResolveSpecies = { null },
                    onBack = {},
                    onGoToScanner = {},
                    onCatchCreature = {},
                    onToggleFavorite = {},
                    onRenameCreature = { _, _ -> },
                    onReleaseCreature = {},
                    onOpenSettings = {},
                    onEnsureCreatureLoaded = { null }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("This Creature Was Released or Moved").assertIsDisplayed()
    }
}
