package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.models.Rarity
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.WildDexScreen
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.CollectionFilter
import com.example.ui.viewmodel.CollectionSort
import com.example.ui.viewmodel.ScannerUiState
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsAndGuideUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `guide tab shows clean manual, top search and filters, and collapsed-by-default accordions`() {
        var settingsClickCount = 0

        composeTestRule.setContent {
            AppTheme {
                GuideScreen(
                    onOpenSettings = { settingsClickCount++ }
                )
            }
        }

        composeTestRule.waitForIdle()

        // Updated manual-only header subtitle & Settings gear button
        composeTestRule.onNodeWithText("Trainer Field Guide").assertIsDisplayed()
        composeTestRule.onNodeWithText("Wildlife scanning & WildDex manual").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Open Settings").assertIsDisplayed()

        // Search input and category filter pills directly at top
        composeTestRule.onNodeWithTag("guide_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guide_category_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guide_category_scanner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guide_category_shortcuts").assertIsDisplayed()

        // Settings cards are no longer in Guide tab
        composeTestRule.onNodeWithTag("trainer_account_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("offline_vision_packs_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("device_benchmark_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("debug_mode_card").assertDoesNotExist()

        // Scroll to Shortcuts topic and verify collapsed by default (steps hidden until tapped)
        composeTestRule.onNodeWithTag("guide_topics_list")
            .performScrollToNode(hasTestTag("help_topic_card_shortcuts"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Personalizing Quick Shortcuts").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(
            "Tap Customize next to Quick Shortcuts on the Scanner screen (or tap the Settings gear icon in the top bar)."
        ).assertCountEquals(0)

        // Clicking accordion card expands it and reveals updated copy
        composeTestRule.onNodeWithTag("help_topic_card_shortcuts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(
            "Tap Customize next to Quick Shortcuts on the Scanner screen (or tap the Settings gear icon in the top bar)."
        ).assertIsDisplayed()

        // Tapping gear icon opens Settings
        composeTestRule.onNodeWithTag("settings_button").performClick()
        assertEquals(1, settingsClickCount)
    }

    @Test
    fun `top-right settings gear icon triggers settings on Scanner tab`() {
        var scannerSettingsClicks = 0

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Idle,
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 2,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = { scannerSettingsClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_button").performClick()
        assertEquals(1, scannerSettingsClicks)
    }

    @Test
    fun `top-right settings gear icon triggers settings on WildDex tab`() {
        var wildDexSettingsClicks = 0

        composeTestRule.setContent {
            AppTheme {
                WildDexScreen(
                    creaturesState = UiState.Success(emptyList()),
                    filteredCreatures = emptyList(),
                    searchQuery = "",
                    selectedFilter = CollectionFilter.ALL,
                    sortMode = CollectionSort.NEWEST,
                    onSearchQueryChange = {},
                    onFilterChange = {},
                    onSortChange = {},
                    onClearFilters = {},
                    onRetryLoad = {},
                    onCreatureClick = {},
                    onToggleFavorite = {},
                    onGoToScanner = {},
                    onTrySample = {},
                    onOpenSettings = { wildDexSettingsClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_button").performClick()
        assertEquals(1, wildDexSettingsClicks)
    }

    @Test
    fun `settings bottom sheet contains all five sections with non-interactive Active in Scanner badge`() {
        composeTestRule.setContent {
            AppTheme {
                SettingsBottomSheet(
                    trainerEmail = "trainer@wilddex.app",
                    currentPrefs = ShortcutPreferences(),
                    visionCatalogState = VisionCatalogState(
                        packs = mapOf(
                            VisionPackId.SCOUT_LITE0 to VisionPackState.Ready(
                                modelPath = "/tmp/scout.tflite",
                                sizeBytes = 5_400_000L
                            ),
                            VisionPackId.RANGER_LITE2 to VisionPackState.NotInstalled
                        ),
                        activePackId = VisionPackId.SCOUT_LITE0
                    ),
                    debugModeEnabled = false,
                    scanTraceLogs = emptyList(),
                    onUpdateShortcutPrefs = { _, _, _ -> },
                    onDownloadVisionPack = {},
                    onCancelVisionDownload = {},
                    onSelectActiveModel = {},
                    onDeleteVisionPack = {},
                    onRunDeviceBenchmark = {},
                    onClearLegacyGemmaStorage = {},
                    onToggleDebugMode = {},
                    onClearScanTraceLogs = {},
                    onScanLogsCopied = {},
                    onSignOutConfirmed = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("trainer_account_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("trainer@wilddex.app").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sign_out_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guide_customize_shortcuts_button").assertDoesNotExist()

        composeTestRule.onNodeWithTag("scanner_preferences_settings_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("show_scanner_tips_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("auto_save_scans_switch").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("offline_vision_packs_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("active_vision_pack_badge_scout_lite0")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasNoClickAction()

        composeTestRule.onNodeWithTag("device_benchmark_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("debug_mode_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings displays Observer as default built-in model alongside Scout and Ranger with no remove button`() {
        var selectedModel: OfflineVisionModel? = null

        composeTestRule.setContent {
            AppTheme {
                SettingsBottomSheet(
                    trainerEmail = "trainer@wilddex.app",
                    currentPrefs = ShortcutPreferences(),
                    visionCatalogState = VisionCatalogState(),
                    debugModeEnabled = false,
                    scanTraceLogs = emptyList(),
                    onUpdateShortcutPrefs = { _, _, _ -> },
                    onDownloadVisionPack = {},
                    onCancelVisionDownload = {},
                    onSelectActiveModel = { selectedModel = it },
                    onDeleteVisionPack = {},
                    onRunDeviceBenchmark = {},
                    onClearLegacyGemmaStorage = {},
                    onToggleDebugMode = {},
                    onClearScanTraceLogs = {},
                    onScanLogsCopied = {},
                    onSignOutConfirmed = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("vision_pack_card_observer").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Observer").assertIsDisplayed()
        composeTestRule.onNodeWithText("Default • Built-in").assertIsDisplayed()
        composeTestRule.onNodeWithText("Built-in • No Download").assertIsDisplayed()
        composeTestRule.onNodeWithTag("active_vision_pack_badge_observer")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasNoClickAction()

        // Observer must never have a remove or uninstall button
        composeTestRule.onNodeWithTag("remove_vision_pack_observer").assertDoesNotExist()
        // Technical implementation details must not be exposed
        composeTestRule.onAllNodesWithText("ML Kit", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("TFLite", substring = true).assertCountEquals(0)

        // Scout and Ranger appear alongside Observer
        composeTestRule.onNodeWithTag("vision_pack_card_scout_lite0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("vision_pack_card_ranger_lite2").performScrollTo().assertIsDisplayed()
        assertEquals(null, selectedModel)
    }

    @Test
    fun `equipping Observer when Scout is active invokes onSelectActiveModel with OBSERVER`() {
        var selectedModel: OfflineVisionModel? = null

        composeTestRule.setContent {
            AppTheme {
                SettingsBottomSheet(
                    trainerEmail = "trainer@wilddex.app",
                    currentPrefs = ShortcutPreferences(),
                    visionCatalogState = VisionCatalogState(
                        packs = mapOf(
                            VisionPackId.SCOUT_LITE0 to VisionPackState.Ready(
                                modelPath = "/tmp/scout.tflite",
                                sizeBytes = 5_400_000L
                            ),
                            VisionPackId.RANGER_LITE2 to VisionPackState.NotInstalled
                        ),
                        activePackId = VisionPackId.SCOUT_LITE0,
                        activeModel = OfflineVisionModel.SCOUT_LITE0
                    ),
                    debugModeEnabled = false,
                    scanTraceLogs = emptyList(),
                    onUpdateShortcutPrefs = { _, _, _ -> },
                    onDownloadVisionPack = {},
                    onCancelVisionDownload = {},
                    onSelectActiveModel = { selectedModel = it },
                    onDeleteVisionPack = {},
                    onRunDeviceBenchmark = {},
                    onClearLegacyGemmaStorage = {},
                    onToggleDebugMode = {},
                    onClearScanTraceLogs = {},
                    onScanLogsCopied = {},
                    onSignOutConfirmed = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("equip_vision_pack_observer").performScrollTo().performClick()
        assertEquals(OfflineVisionModel.OBSERVER, selectedModel)
        composeTestRule.onNodeWithTag("remove_vision_pack_observer").assertDoesNotExist()
    }

    @Test
    fun `consolidated scanner status card accurately reflects scan readiness and offline model availability`() {
        val scannerState = androidx.compose.runtime.mutableStateOf<ScannerUiState>(ScannerUiState.Idle)
        val catalogState = androidx.compose.runtime.mutableStateOf(VisionCatalogState())

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = scannerState.value,
                    visionCatalogState = catalogState.value,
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
        composeTestRule.onNodeWithTag("consolidated_scanner_status_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ready to scan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Offline ready • Observer").assertIsDisplayed()
        // Duplicate sample trigger removed from status card
        composeTestRule.onAllNodes(
            hasTestTag("consolidated_scanner_status_card") and
                hasText("try a sample", substring = true, ignoreCase = true)
        ).assertCountEquals(0)
        composeTestRule.onAllNodes(
            hasAnyAncestor(hasTestTag("consolidated_scanner_status_card")) and
                hasText("try a sample", substring = true, ignoreCase = true),
            useUnmergedTree = true
        ).assertCountEquals(0)
        composeTestRule.onAllNodes(
            hasText("try a sample", substring = true, ignoreCase = true) and hasClickAction()
        ).assertCountEquals(1) // Only the dedicated "Try a sample creature" button

        // Reflect unavailable equipped model truthfully
        composeTestRule.runOnIdle {
            catalogState.value = VisionCatalogState(
                activePackId = VisionPackId.SCOUT_LITE0,
                activeModel = OfflineVisionModel.SCOUT_LITE0,
                packs = mapOf(
                    VisionPackId.SCOUT_LITE0 to VisionPackState.NotInstalled,
                    VisionPackId.RANGER_LITE2 to VisionPackState.NotInstalled
                )
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("consolidated_scanner_status_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Ready to scan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Scout Vision unavailable • Tap to manage").assertIsDisplayed()
    }

    @Test
    fun `consolidated scan screen removes duplicate shortcuts, shows Recently Spotted, and collapses tips after first scan`() {
        var clickedCreatureId: String? = null
        val fox = SpeciesEntry(
            id = "fox_1",
            speciesKey = "red_fox",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            rarity = Rarity.UNCOMMON.name
        )

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Idle,
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(listOf(fox)),
                    shortcutPrefs = ShortcutPreferences(showScannerTips = false),
                    caughtCount = 1,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = { clickedCreatureId = it },
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("primary_scan_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("choose_photo_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose a photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("try_sample_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Try a sample creature").assertIsDisplayed()

        // Redundant navigation shortcuts and debug log are absent
        composeTestRule.onAllNodesWithText("Quick Scan").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Field Guide").assertCountEquals(0)
        composeTestRule.onNodeWithTag("debug_trace_panel").assertDoesNotExist()

        // Recently Spotted renders and navigates on tap
        composeTestRule.onNodeWithTag("recently_spotted_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("recent_creature_card_red_fox").performScrollTo().performClick()
        assertEquals("fox_1", clickedCreatureId)

        // Quick tips default collapsed when showScannerTips=false and expand on tap
        composeTestRule.onNodeWithTag("quick_tips_body").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_tips_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_tips_body").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `vision pack technical specifications are collapsed by default and expand with verified details and clickable links`() {
        val openedUrls = mutableListOf<String>()
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUrls.add(uri)
            }
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides fakeUriHandler) {
                AppTheme {
                    SettingsBottomSheet(
                        trainerEmail = "trainer@wilddex.app",
                        currentPrefs = ShortcutPreferences(),
                        visionCatalogState = VisionCatalogState(),
                        debugModeEnabled = false,
                        scanTraceLogs = emptyList(),
                        onUpdateShortcutPrefs = { _, _, _ -> },
                        onDownloadVisionPack = {},
                        onCancelVisionDownload = {},
                        onSelectActiveModel = {},
                        onDeleteVisionPack = {},
                        onRunDeviceBenchmark = {},
                        onClearLegacyGemmaStorage = {},
                        onToggleDebugMode = {},
                        onClearScanTraceLogs = {},
                        onScanLogsCopied = {},
                        onSignOutConfirmed = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Collapsed by default across all three cards
        composeTestRule.onNodeWithTag("technical_specs_toggle_observer").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("technical_specs_toggle_scout_lite0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("technical_specs_toggle_ranger_lite2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("technical_specs_content_observer").assertDoesNotExist()
        composeTestRule.onNodeWithTag("technical_specs_content_scout_lite0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("technical_specs_content_ranger_lite2").assertDoesNotExist()

        // Expand Observer: omits unverified architecture/dataset/format fields, shows verified ML Kit attribution
        composeTestRule.onNodeWithTag("technical_specs_toggle_observer").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("technical_specs_content_observer").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google (ML Kit)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Google ML Kit Image Labeling (on-device)").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Model architecture").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Training dataset").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Model format and quantization").assertCountEquals(0)

        composeTestRule.onNodeWithTag("technical_specs_source_link_observer").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("technical_specs_license_link_observer").performScrollTo().performClick()
        assertEquals(
            listOf(
                "https://developers.google.com/ml-kit/vision/image-labeling/android",
                "https://developers.google.com/ml-kit/terms"
            ),
            openedUrls
        )
        openedUrls.clear()

        // Collapse Observer back
        composeTestRule.onNodeWithTag("technical_specs_toggle_observer").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("technical_specs_content_observer").assertDoesNotExist()

        // Expand Scout Vision Pack: shows all verified fields and clickable links
        composeTestRule.onNodeWithTag("technical_specs_toggle_scout_lite0").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("technical_specs_content_scout_lite0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("EfficientNet-Lite0 (224 × 224 RGB)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Google (TensorFlow / Google AI Edge MediaPipe)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("LiteRT").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ImageNet-1k (1,000 classes)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("TensorFlow Lite – INT8").performScrollTo().assertIsDisplayed()

        // Internal pack IDs must never be exposed
        composeTestRule.onAllNodesWithText("SCOUT_LITE0", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("RANGER_LITE2", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(".tflite", substring = true).assertCountEquals(0)

        composeTestRule.onNodeWithTag("technical_specs_source_link_scout_lite0").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("technical_specs_license_link_scout_lite0").performScrollTo().performClick()
        assertEquals(
            listOf(
                "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
                "https://www.apache.org/licenses/LICENSE-2.0"
            ),
            openedUrls
        )
        openedUrls.clear()

        // Expand Ranger Vision Pack: shows EfficientNet-Lite2 architecture
        composeTestRule.onNodeWithTag("technical_specs_toggle_ranger_lite2").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("technical_specs_content_ranger_lite2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("EfficientNet-Lite2 (260 × 260 RGB)").performScrollTo().assertIsDisplayed()
    }
}
