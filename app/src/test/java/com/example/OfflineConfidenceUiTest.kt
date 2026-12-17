package com.example

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.VisionCatalogState
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Rarity
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.ui.screens.OverviewTab
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.ScannerUiState
import com.example.ui.viewmodel.UiState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineConfidenceUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun baseSpecies(
        aiSource: AiEngineSource,
        confidenceScore: Double? = null,
        shortDescription: String = "Spotted in sunlit meadows."
    ): SpeciesEntry = SpeciesEntry(
        id = "doc_1",
        speciesKey = "unprofiled_fox",
        commonName = "Red Fox",
        scientificName = "Vulpes vulpes",
        rarity = Rarity.UNCOMMON.name,
        habitat = "Forests",
        diet = "Omnivore",
        shortDescription = shortDescription,
        lore = Lore("Sci", "Folk", "Poem"),
        sourceType = if (aiSource == AiEngineSource.SAMPLE) "sample" else "scanned",
        aiSource = aiSource.storageKey,
        confidenceScore = confidenceScore
    )

    @Test
    fun `overview tab displays High Confidence above 75 percent for offline scan`() {
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = baseSpecies(AiEngineSource.GEMMA_LOCAL, confidenceScore = 0.88))
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("Match Confidence").assertIsDisplayed()
        composeTestRule.onNodeWithText("88%").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confidence_tier_badge_high").assertIsDisplayed()
        composeTestRule.onNodeWithText("High Confidence").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_low_confidence_notice").assertDoesNotExist()
    }

    @Test
    fun `overview tab displays Moderate Match for 50 to 75 percent inclusive offline scan`() {
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = baseSpecies(AiEngineSource.GEMMA_LOCAL, confidenceScore = 0.75))
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("75%").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confidence_tier_badge_accepted").assertIsDisplayed()
        composeTestRule.onNodeWithText("Moderate Match").assertIsDisplayed()
    }

    @Test
    fun `overview tab surfaces low confidence notice for earlier offline encounter below 50 percent`() {
        val legacyLow = baseSpecies(
            aiSource = AiEngineSource.GEMMA_LOCAL,
            confidenceScore = null,
            shortDescription = "Fox spotted in the wild and logged by WildDex's instant offline classifier. Field cues matched Red Fox (38%)."
        )
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = legacyLow)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("38%").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confidence_tier_badge_low").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_low_confidence_notice").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Low offline confidence — this earlier Offline Dex sighting wasn't confirmed confidently. Try re-scanning a clearer photo."
        ).assertIsDisplayed()
    }

    @Test
    fun `overview tab displays unrecorded status for earlier offline encounter without stored score`() {
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = baseSpecies(AiEngineSource.GEMMA_LOCAL, confidenceScore = null))
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_unrecorded").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not recorded (earlier scan)").assertIsDisplayed()
    }

    @Test
    fun `overview tab displays Gemini attribution without confidence row for online and on-device Gemini`() {
        val sourceState = androidx.compose.runtime.mutableStateOf(AiEngineSource.GEMINI_CLOUD)
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = baseSpecies(sourceState.value, confidenceScore = null))
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Gemini").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertDoesNotExist()

        composeTestRule.runOnIdle {
            sourceState.value = AiEngineSource.GEMINI_NANO
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Gemini").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertDoesNotExist()
    }

    @Test
    fun `overview tab displays exact vision pack attribution and confidence row for Observer, Scout, and Ranger`() {
        val sourceState = androidx.compose.runtime.mutableStateOf(AiEngineSource.OBSERVER)
        composeTestRule.setContent {
            AppTheme {
                OverviewTab(species = baseSpecies(sourceState.value, confidenceScore = 0.86))
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Observer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("86%").assertIsDisplayed()

        composeTestRule.runOnIdle { sourceState.value = AiEngineSource.SCOUT }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Scout Vision Pack").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()

        composeTestRule.runOnIdle { sourceState.value = AiEngineSource.RANGER }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ranger Vision Pack").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_confidence_row").assertIsDisplayed()
    }

    @Test
    fun `scanner error state preserves existing message, shows low confidence note, and gates online scan behind consent`() {
        var consentedUri: Uri? = null
        val photoUri = "content://media/external/images/media/42"

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Error(
                        title = "Could Not Identify Photo",
                        message = "Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature.",
                        lastPhotoUri = photoUri,
                        lowConfidenceScore = 0.42f,
                        canRequestOnlineFallback = true
                    ),
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 0,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = { consentedUri = it },
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scan_error_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Could Not Identify Photo") and hasAnyAncestor(hasTestTag("scan_error_card"))
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature.") and
                hasAnyAncestor(hasTestTag("scan_error_card"))
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("low_confidence_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Low Observer Confidence (42%)").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Observer couldn't confirm this sighting confidently offline. You can ask the Online Expert to inspect this photo."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("consent_online_scan_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ask Online Expert").assertIsDisplayed()

        composeTestRule.onNodeWithTag("consent_online_scan_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(Uri.parse(photoUri), consentedUri)
    }

    @Test
    fun `scanner low confidence notice identifies Scout Vision Pack and Ranger Vision Pack by display name`() {
        val photoUri = "content://media/external/images/media/43"
        val modelState = androidx.compose.runtime.mutableStateOf(OfflineVisionModel.SCOUT_LITE0)

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Error(
                        title = "Could Not Identify Photo",
                        message = "Couldn't spot a clear animal in that photo. Try a closer, well-lit photo or test a Sample Creature.",
                        lastPhotoUri = photoUri,
                        lowConfidenceScore = 0.39f,
                        lowConfidenceModel = modelState.value,
                        canRequestOnlineFallback = true
                    ),
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 0,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("low_confidence_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Low Scout Vision Pack Confidence (39%)").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Scout Vision Pack couldn't confirm this sighting confidently offline. You can ask the Online Expert to inspect this photo."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("consent_online_scan_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ask Online Expert").assertIsDisplayed()

        composeTestRule.runOnIdle {
            modelState.value = OfflineVisionModel.RANGER_LITE2
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("low_confidence_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Low Ranger Vision Pack Confidence (39%)").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Ranger Vision Pack couldn't confirm this sighting confidently offline. You can ask the Online Expert to inspect this photo."
        ).assertIsDisplayed()
    }

    @Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
    @Test
    fun `wilddex collection displays Observer, Scout, Ranger, and Gemini badges on captured creatures`() {
        val captured = listOf(
            baseSpecies(AiEngineSource.OBSERVER, confidenceScore = 0.85).copy(id = "1", speciesKey = "red_fox", commonName = "Red Fox"),
            baseSpecies(AiEngineSource.SCOUT, confidenceScore = 0.88).copy(id = "2", speciesKey = "barn_owl", commonName = "Barn Owl"),
            baseSpecies(AiEngineSource.RANGER, confidenceScore = 0.92).copy(id = "3", speciesKey = "gray_wolf", commonName = "Gray Wolf"),
            baseSpecies(AiEngineSource.GEMINI_CLOUD, confidenceScore = null).copy(id = "4", speciesKey = "snow_leopard", commonName = "Snow Leopard")
        )

        composeTestRule.setContent {
            AppTheme {
                com.example.ui.screens.WildDexScreen(
                    creaturesState = com.example.ui.viewmodel.UiState.Success(captured),
                    filteredCreatures = captured,
                    searchQuery = "",
                    selectedFilter = com.example.ui.viewmodel.CollectionFilter.ALL,
                    sortMode = com.example.ui.viewmodel.CollectionSort.NEWEST,
                    onSearchQueryChange = {},
                    onFilterChange = {},
                    onSortChange = {},
                    onClearFilters = {},
                    onRetryLoad = {},
                    onCreatureClick = {},
                    onToggleFavorite = {},
                    onGoToScanner = {},
                    onTrySample = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val listNode = composeTestRule.onNodeWithTag("wilddex_creature_list")
        listNode.performScrollToIndex(0)
        composeTestRule.onNodeWithTag("ai_engine_badge_observer", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Observer", useUnmergedTree = true).assertIsDisplayed()

        listNode.performScrollToIndex(1)
        composeTestRule.onNodeWithTag("ai_engine_badge_scout", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Scout", useUnmergedTree = true).assertIsDisplayed()

        listNode.performScrollToIndex(2)
        composeTestRule.onNodeWithTag("ai_engine_badge_ranger", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Ranger", useUnmergedTree = true).assertIsDisplayed()

        listNode.performScrollToIndex(3)
        composeTestRule.onNodeWithTag("ai_engine_badge_gemini_cloud", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Gemini", useUnmergedTree = true).assertIsDisplayed()
    }
}
