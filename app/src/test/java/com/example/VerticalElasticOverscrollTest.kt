package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.data.models.Ability
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.components.ElasticBottomOverscrollContainer
import com.example.ui.components.ElasticOverscrollOffsetKey
import com.example.ui.components.ElasticVerticalOverscrollOffsetKey
import com.example.ui.screens.DetailsPagerScreen
import com.example.ui.screens.PrimaryTabsPager
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VerticalElasticOverscrollTest {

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
            shortDescription = "Sample description for $name. ".repeat(12),
            abilities = listOf(Ability("Agility", 0.8f)),
            moves = listOf(Move("Dash", "Speed")),
            lore = Lore("Sci $name", "Folk $name", "Poem $name")
        )

    @Test
    fun `bottom overscroll stretches elastically past bottom edge, springs back, and does not trigger at top edge`() {
        composeTestRule.setContent {
            AppTheme {
                val scrollState = rememberScrollState()
                ElasticBottomOverscrollContainer(
                    canOverscrollBottom = { !scrollState.canScrollForward },
                    testTag = "test_bottom_overscroll"
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .testTag("test_vertical_scroll")
                    ) {
                        repeat(15) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                            ) {
                                Text("Item $index")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Pulling down at the top edge should NOT trigger bottom overscroll
        composeTestRule.onNodeWithTag("test_vertical_scroll").performTouchInput {
            down(center)
            moveBy(Offset(0f, 260f))
        }
        composeTestRule.waitForIdle()
        val topDragOffset = composeTestRule.onNodeWithTag("test_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertEquals(0f, topDragOffset, 0.1f)
        composeTestRule.onNodeWithTag("test_vertical_scroll").performTouchInput { up() }
        composeTestRule.waitForIdle()

        // Scroll to the bottom item
        composeTestRule.onNodeWithText("Item 14").performScrollTo()
        composeTestRule.waitForIdle()

        // Drag upward past the bottom edge -> negative elastic offset
        composeTestRule.onNodeWithTag("test_vertical_scroll").performTouchInput {
            down(center)
            moveBy(Offset(0f, -260f))
        }
        composeTestRule.waitForIdle()
        val stretchedOffset = composeTestRule.onNodeWithTag("test_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertTrue(
            "Expected negative vertical rubber-band offset at bottom edge, got $stretchedOffset",
            stretchedOffset < 0f
        )

        // Releasing springs back smoothly to 0
        composeTestRule.onNodeWithTag("test_vertical_scroll").performTouchInput { up() }
        composeTestRule.waitForIdle()
        val settledOffset = composeTestRule.onNodeWithTag("test_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertEquals(0f, settledOffset, 0.5f)
    }

    @Test
    fun `vertical bottom overscroll inside primary tabs pager preserves horizontal tab swipe`() {
        var latestPage = -1

        composeTestRule.setContent {
            AppTheme {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
                latestPage = pagerState.currentPage
                PrimaryTabsPager(
                    pagerState = pagerState,
                    scannerContent = {
                        val scrollState = rememberScrollState()
                        ElasticBottomOverscrollContainer(
                            canOverscrollBottom = { !scrollState.canScrollForward },
                            testTag = "tab0_bottom_overscroll"
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .testTag("tab0_vertical_scroll")
                            ) {
                                Text("Tab 0 Top")
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                ) {
                                    Text("Tab 0 Bottom")
                                }
                            }
                        }
                    },
                    wildDexContent = {
                        Box(Modifier.fillMaxSize().testTag("tab1_marker")) {
                            Text("Tab 1")
                        }
                    },
                    guideContent = {
                        Box(Modifier.fillMaxSize().testTag("tab2_marker")) {
                            Text("Tab 2")
                        }
                    }
                )
            }
        }

        composeTestRule.waitForIdle()

        // Drag upward past bottom edge inside Tab 0
        composeTestRule.onNodeWithTag("tab0_vertical_scroll").performTouchInput {
            down(center)
            moveBy(Offset(0f, -260f))
        }
        composeTestRule.waitForIdle()

        val verticalStretch = composeTestRule.onNodeWithTag("tab0_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        val horizontalStretch = composeTestRule.onNodeWithTag("primary_overscroll_container")
            .fetchSemanticsNode()
            .config[ElasticOverscrollOffsetKey]

        assertTrue("Expected negative vertical stretch, got $verticalStretch", verticalStretch < 0f)
        assertEquals(0f, horizontalStretch, 0.1f)

        composeTestRule.onNodeWithTag("tab0_vertical_scroll").performTouchInput { up() }
        composeTestRule.waitForIdle()

        // Horizontal swipe navigation remains unchanged
        composeTestRule.onNodeWithTag("primary_screen_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        assertEquals(1, latestPage)
        composeTestRule.onNodeWithTag("tab1_marker").assertIsDisplayed()
    }

    @Test
    fun `details pager supports bottom vertical overscroll alongside horizontal card swiping`() {
        val fox = sampleSpecies("id_fox", "Red Fox", "red_fox")
        val raven = sampleSpecies("id_raven", "Common Raven", "common_raven")
        val all = listOf(fox, raven)

        composeTestRule.setContent {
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

        // Swipe up to reach the bottom of Red Fox's details card
        composeTestRule.onAllNodesWithTag("details_bottom_overscroll_container").onFirst().performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        // Drag past the bottom edge
        composeTestRule.onAllNodesWithTag("details_bottom_overscroll_container").onFirst().performTouchInput {
            down(center)
            moveBy(Offset(0f, -260f))
        }
        composeTestRule.waitForIdle()

        val bottomStretch = composeTestRule.onAllNodesWithTag("details_bottom_overscroll_container").onFirst()
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertTrue("Expected negative vertical stretch on details bottom, got $bottomStretch", bottomStretch < 0f)

        composeTestRule.onAllNodesWithTag("details_bottom_overscroll_container").onFirst().performTouchInput { up() }
        composeTestRule.waitForIdle()

        // Swiping horizontally still navigates to the next creature card
        composeTestRule.onNodeWithTag("creature_card_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Card 2 of 2 • Caught in My WildDex").assertIsDisplayed()
    }

    @Test
    fun `lazy column bottom overscroll stretches past bottom edge, reverses symmetrically, and springs back`() {
        composeTestRule.setContent {
            AppTheme {
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                ElasticBottomOverscrollContainer(
                    canOverscrollBottom = { !listState.canScrollForward },
                    testTag = "lazy_bottom_overscroll"
                ) {
                    androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("test_lazy_column")
                    ) {
                        items(20) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                            ) {
                                Text("Row $index")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Scroll to the last item
        composeTestRule.onNodeWithTag("test_lazy_column").performTouchInput { swipeUp() }
        composeTestRule.onNodeWithTag("test_lazy_column").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        // Drag upward past bottom edge
        composeTestRule.onNodeWithTag("test_lazy_column").performTouchInput {
            down(center)
            moveBy(Offset(0f, -260f))
        }
        composeTestRule.waitForIdle()
        val stretched = composeTestRule.onNodeWithTag("lazy_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertTrue("Expected negative stretch on LazyColumn bottom edge, got $stretched", stretched < 0f)

        // Reverse drag downward partially -> pulls back symmetrically toward 0
        composeTestRule.onNodeWithTag("test_lazy_column").performTouchInput {
            moveBy(Offset(0f, 120f))
        }
        composeTestRule.waitForIdle()
        val reducedStretch = composeTestRule.onNodeWithTag("lazy_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertTrue(
            "Expected stretch to reduce toward 0 on reverse drag (was $stretched, now $reducedStretch)",
            reducedStretch > stretched && reducedStretch <= 0f
        )

        // Release -> springs back to 0
        composeTestRule.onNodeWithTag("test_lazy_column").performTouchInput { up() }
        composeTestRule.waitForIdle()
        val settled = composeTestRule.onNodeWithTag("lazy_bottom_overscroll")
            .fetchSemanticsNode()
            .config[ElasticVerticalOverscrollOffsetKey]
        assertEquals(0f, settled, 0.5f)
    }
}
